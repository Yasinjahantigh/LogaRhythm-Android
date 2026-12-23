/**
 * AI Lyrics Studio backend for Admin Panel.
 * - Full-track audio search & download via RadioJavan (Persian 320/128kbps MP3) and JioSaavn (160/96/320kbps M4A/MP4)
 * - Fast-path synced LRC lookup via LRCLIB (skips audio download & Whisper when synced LRC already exists)
 * - Groq Whisper (`whisper-large-v3-turbo` / `whisper-large-v3`) transcription -> timestamped LRC
 * - Multi-model ordered Google Gemini fallback (handles 429/403/503 quota exhaustion seamlessly)
 * - Fully automated single-track & batch endpoint (`POST /admin/api/lyrics/ai/auto-track`)
 */

import { adminJson, field, parseAdminBody, sanitizeMultiline } from "./lib/http.js";
import { getSetting, setSetting } from "./lib/telegram.js";
import { ensureD1Schema, recordAudit } from "./db/schema.js";
import {
  hasLrcTimestamps,
  insertLyricsSubmission,
  normalizeLyricsTrackKey,
  upsertLiveLyric
} from "./lyrics.js";

const CONFIG_KEY = "lyrics_ai_config";
const DEFAULT_GROQ_MODEL = "whisper-large-v3-turbo";
const DEFAULT_GEMINI_MODELS = [
  "gemini-2.5-flash",
  "gemini-2.5-flash-lite",
  "gemini-2.0-flash",
  "gemini-1.5-flash"
];
const MAX_AUDIO_BYTES = 18 * 1024 * 1024;
const MIN_AUDIO_BYTES = 150_000;
const MIN_FULL_TRACK_MS = 45_000;
const MAX_BODY_AI = 20 * 1024 * 1024;

const RADIOJAVAN_HOSTS = [
  "https://api.radiojavan.com",
  "https://api-2.radiojavan.com",
  "https://rj.app"
];
const PIPED_HOSTS = [
  "https://pipedapi.kavin.rocks",
  "https://pipedapi.adminforge.de",
  "https://api.piped.private.coffee"
];
const PERSIAN_MUSIC_SITES = [
  { host: "alismusic.ir", name: "AlisMusic" },
  { host: "sahand-music.ir", name: "SahandMusic" },
  { host: "musics-fa.com", name: "MusicsFa" },
  { host: "upmusics.com", name: "UpMusics" },
  { host: "rozmusic.com", name: "RozMusic" },
  { host: "melonmusic.ir", name: "MelonMusic" },
  { host: "golsarmusic.ir", name: "GolsarMusic" }
];
const RADIOJAVAN_UA = "Radio Javan/10.7.6 (Android; Android OS 14; en)";
const BROWSER_UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

function timeoutSignal(ms = 4500) {
  return typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function"
    ? AbortSignal.timeout(ms)
    : undefined;
}

function urlSlugText(url) {
  const raw = String(url || "").trim();
  if (!raw) return "";
  let decoded = raw;
  try {
    decoded = decodeURIComponent(raw);
  } catch {
    // ignore malformed URI escapes
  }
  return decoded
    .replace(/^https?:\/\/[^/]+/i, " ")
    .replace(/\?.*$/, " ")
    .replace(/[._/\-+\[\]()]+/g, " ")
    .trim();
}

function maskKey(k) {
  const s = String(k || "").trim();
  if (!s) return "";
  if (s.length <= 8) return "••••";
  return `${s.slice(0, 4)}…${s.slice(-4)}`;
}

function normalizeList(input, fallback = []) {
  const arr = Array.isArray(input)
    ? input
    : typeof input === "string"
      ? input.split(/[\r\n,]+/)
      : [];
  const cleaned = arr.map((x) => String(x || "").trim()).filter(Boolean);
  return cleaned.length ? cleaned : [...fallback];
}

function decodeHtmlEntities(text) {
  return String(text || "")
    .replace(/&quot;/g, "\"")
    .replace(/&amp;/g, "&")
    .replace(/&#039;/g, "'")
    .replace(/&apos;/g, "'")
    .trim();
}

export function normalizeMatchText(text) {
  return String(text || "")
    .toLowerCase()
    .replace(/ي/g, "ی")
    .replace(/ك/g, "ک")
    .replace(/[\u064B-\u065F\u0670\u200C]/g, "")
    .replace(/[\(\[\{][^\)\]\}]*[\)\]\}]/g, " ")
    .replace(/[^a-z0-9\u0600-\u06FF]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function tokenOverlap(a, b) {
  const ta = normalizeMatchText(a).split(" ").filter(Boolean);
  const tb = normalizeMatchText(b).split(" ").filter(Boolean);
  if (!ta.length || !tb.length) return 0;
  const setB = new Set(tb);
  let matches = 0;
  for (const tok of ta) {
    if (setB.has(tok)) matches++;
  }
  return matches / Math.max(ta.length, tb.length);
}

export function scoreTrackMatch(candidate, targetTitle, targetArtist = "", targetDurationMs = 0) {
  const candDuration = Number(candidate?.durationMs) || 0;
  if (candDuration > 0 && candDuration < MIN_FULL_TRACK_MS) {
    return -1;
  }
  const tTitle = normalizeMatchText(targetTitle);
  if (!tTitle) return 0;

  const slugText = [urlSlugText(candidate?.audioUrl), urlSlugText(candidate?.webpageLink)].filter(Boolean).join(" ");
  const combinedNorm = normalizeMatchText([candidate?.title || "", candidate?.artist || "", slugText].join(" "));
  const cTitle = normalizeMatchText(candidate?.title || "");

  let titleScore = Math.max(tokenOverlap(tTitle, cTitle), tokenOverlap(tTitle, combinedNorm));
  if (cTitle === tTitle) titleScore = 1;
  else if ((cTitle && (cTitle.includes(tTitle) || tTitle.includes(cTitle))) || combinedNorm.includes(tTitle)) {
    titleScore = Math.max(titleScore, 0.88);
  }

  const hasArtist = Boolean(normalizeMatchText(targetArtist));
  let artistScore = 0;
  if (hasArtist) {
    const tArt = normalizeMatchText(targetArtist);
    const cArt = normalizeMatchText(candidate?.artist || "");
    artistScore = Math.max(cArt ? tokenOverlap(tArt, cArt) : 0, tokenOverlap(tArt, combinedNorm));
    if (cArt === tArt) artistScore = 1;
    else if ((cArt && (cArt.includes(tArt) || tArt.includes(cArt))) || combinedNorm.includes(tArt)) {
      artistScore = Math.max(artistScore, 0.88);
    }
  }

  // If title is fully matched in URL/slug and artist is also matched, boost strongly (Finglish URLs on Persian pages)
  const titleTokens = tTitle.split(" ").filter(Boolean);
  const combinedTokenSet = new Set(combinedNorm.split(" ").filter(Boolean));
  if (titleTokens.length && titleTokens.every((tok) => combinedTokenSet.has(tok))) {
    titleScore = Math.max(titleScore, 0.92);
  }

  let durBonus = 0;
  const tDur = Number(targetDurationMs) || 0;
  if (tDur >= MIN_FULL_TRACK_MS && candDuration >= MIN_FULL_TRACK_MS) {
    const diff = Math.abs(candDuration - tDur);
    if (diff <= 12_000) durBonus = 0.1;
    else if (diff <= 25_000) durBonus = 0.05;
  }

  if (!hasArtist) {
    return Math.min(1, titleScore * 0.9 + durBonus);
  }
  return Math.min(1, titleScore * 0.65 + artistScore * 0.25 + durBonus);
}

export async function getAiConfigRaw(db) {
  await ensureD1Schema(db);
  const stored = await getSetting(db, CONFIG_KEY, {});
  const groqApiKey = typeof stored?.groqApiKey === "string" ? stored.groqApiKey.trim() : "";
  const groqModel = stored?.groqModel === "whisper-large-v3" ? "whisper-large-v3" : DEFAULT_GROQ_MODEL;
  const geminiApiKeys = Array.isArray(stored?.geminiApiKeys)
    ? stored.geminiApiKeys.map((k) => String(k || "").trim()).filter(Boolean)
    : [];
  const geminiModels = Array.isArray(stored?.geminiModels) && stored.geminiModels.length
    ? stored.geminiModels.map((m) => String(m || "").trim()).filter(Boolean)
    : [...DEFAULT_GEMINI_MODELS];
  return { groqApiKey, groqModel, geminiApiKeys, geminiModels };
}

export async function getAiConfigMasked(db) {
  const cfg = await getAiConfigRaw(db);
  return {
    hasGroqKey: Boolean(cfg.groqApiKey),
    groqKeyPreview: maskKey(cfg.groqApiKey),
    groqModel: cfg.groqModel,
    geminiKeysCount: cfg.geminiApiKeys.length,
    geminiKeyPreviews: cfg.geminiApiKeys.map(maskKey),
    geminiModels: cfg.geminiModels
  };
}

export async function handleGetLyricsAiConfig(db) {
  return adminJson(await getAiConfigMasked(db));
}

export async function handleSaveLyricsAiConfig(request, db) {
  const parsed = await parseAdminBody(request, 32768);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const existing = await getAiConfigRaw(db);

  let groqApiKey = existing.groqApiKey;
  if (b.clearGroqKey) {
    groqApiKey = "";
  } else if (typeof b.groqApiKey === "string" && b.groqApiKey.trim()) {
    groqApiKey = b.groqApiKey.trim().slice(0, 200);
  }

  const groqModel = b.groqModel === "whisper-large-v3" ? "whisper-large-v3" : DEFAULT_GROQ_MODEL;

  let geminiApiKeys = existing.geminiApiKeys;
  if (b.clearGeminiKeys) {
    geminiApiKeys = [];
  } else if (b.replaceGeminiKeys && b.geminiApiKeys !== undefined) {
    geminiApiKeys = normalizeList(b.geminiApiKeys).map((k) => k.slice(0, 200)).slice(0, 20);
  } else if (typeof b.geminiApiKeys === "string" && b.geminiApiKeys.trim()) {
    geminiApiKeys = normalizeList(b.geminiApiKeys).map((k) => k.slice(0, 200)).slice(0, 20);
  } else if (Array.isArray(b.geminiApiKeys) && b.geminiApiKeys.length > 0) {
    geminiApiKeys = normalizeList(b.geminiApiKeys).map((k) => k.slice(0, 200)).slice(0, 20);
  }

  const geminiModels = b.geminiModels !== undefined
    ? normalizeList(b.geminiModels, DEFAULT_GEMINI_MODELS).map((m) => m.replace(/^models\//, "").slice(0, 80)).slice(0, 12)
    : existing.geminiModels;

  await setSetting(db, CONFIG_KEY, {
    groqApiKey,
    groqModel,
    geminiApiKeys,
    geminiModels
  });
  await recordAudit(db, "lyrics_ai_config", "update", `models=${geminiModels.length},geminiKeys=${geminiApiKeys.length},groq=${Boolean(groqApiKey)}`);
  return adminJson({ ok: true, config: await getAiConfigMasked(db) });
}

export function formatLrcTime(seconds) {
  const s = Math.max(0, Number(seconds) || 0);
  const mins = Math.floor(s / 60);
  const secs = Math.floor(s % 60);
  const cs = Math.floor((s - Math.floor(s)) * 100);
  return `[${String(mins).padStart(2, "0")}:${String(secs).padStart(2, "0")}.${String(cs).padStart(2, "0")}]`;
}

export function segmentsToLrc(segments) {
  if (!Array.isArray(segments)) return "";
  return segments
    .map((seg) => {
      const text = String(seg?.text || "").replace(/\s+/g, " ").trim();
      if (!text) return "";
      return `${formatLrcTime(seg?.start || 0)} ${text}`;
    })
    .filter(Boolean)
    .join("\n");
}

function normKey(artist, title) {
  return `${normalizeMatchText(artist)}::${normalizeMatchText(title)}`;
}

async function fetchJsonSafe(url, headers = {}, timeoutMs = 4500) {
  try {
    const init = { headers, redirect: "follow" };
    const sig = timeoutSignal(timeoutMs);
    if (sig) init.signal = sig;
    const res = await fetch(url, init);
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  }
}

async function fetchTextSafe(url, headers = {}, timeoutMs = 4500) {
  try {
    const init = { headers, redirect: "follow" };
    const sig = timeoutSignal(timeoutMs);
    if (sig) init.signal = sig;
    const res = await fetch(url, init);
    if (!res.ok) return "";
    return await res.text();
  } catch {
    return "";
  }
}

function extractMp3Urls(html) {
  const matches = String(html || "").match(/https?:\/\/[^\s"'<>]+\.mp3(?:\?[^\s"'<>]*)?/gi) || [];
  const seen = new Set();
  const out = [];
  for (const m of matches) {
    const clean = decodeHtmlEntities(m).replace(/[,);]+$/, "");
    if (seen.has(clean)) continue;
    seen.add(clean);
    out.push(clean);
  }
  return out;
}

function extractPostTitle(html, fallbackUrl = "") {
  const h1 = /<h1[^>]*>([\s\S]*?)<\/h1>/i.exec(html);
  const titleTag = /<title[^>]*>([\s\S]*?)<\/title>/i.exec(html);
  const raw = (h1?.[1] || titleTag?.[1] || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim();
  if (raw) return decodeHtmlEntities(raw).slice(0, 120);
  const filePart = String(fallbackUrl || "").split("/").pop()?.split("?")[0] || "";
  return decodeHtmlEntities(filePart.replace(/\.mp3$/i, "").replace(/[._-]+/g, " ")).trim().slice(0, 120) || "MP3 Track";
}

function extractCandidatePostUrls(html, host) {
  const escapedHost = host.replace(/\./g, "\\.");
  const re = new RegExp(`href=["'](https?:\\/\\/(?:www\\.)?${escapedHost}\\/[^"'#\\s]+)["']`, "gi");
  const skipRe = /\/(?:category|tag|page|wp-content|wp-json|wp-includes|feed|author|comments|contact|about)\/|[\?&]s=|\.(?:jpg|jpeg|png|webp|gif|svg|css|js|mp3|zip|rar|pdf)(?:\?|$)/i;
  const seen = new Set();
  const out = [];
  let m;
  while ((m = re.exec(html)) !== null) {
    const url = decodeHtmlEntities(m[1]);
    if (skipRe.test(url)) continue;
    const stripped = url.replace(/^https?:\/\/[^/]+\/?/i, "");
    if (!stripped || stripped.length < 4) continue;
    if (seen.has(url)) continue;
    seen.add(url);
    out.push(url);
    if (out.length >= 2) break;
  }
  return out;
}

function groupMp3Variants(mp3Urls, sourceName, webpageLink, pageTitle) {
  const groups = new Map();
  for (const url of mp3Urls) {
    const lower = url.toLowerCase();
    const is128 = /(?:^|[^0-9])128(?:[^0-9]|$)/.test(lower);
    const is320 = /(?:^|[^0-9])320(?:[^0-9]|$)/.test(lower);
    const groupKey = url
      .toLowerCase()
      .replace(/([._\-/])(?:128|320)(?=[._\-/]|$)/g, "$1Q")
      .replace(/\?.*$/, "");
    let entry = groups.get(groupKey);
    if (!entry) {
      entry = { u128: "", u320: "", other: "" };
      groups.set(groupKey, entry);
    }
    if (is128 && !entry.u128) entry.u128 = url;
    else if (is320 && !entry.u320) entry.u320 = url;
    else if (!entry.other) entry.other = url;
  }
  const items = [];
  for (const [gk, g] of groups.entries()) {
    const audioUrl = g.u128 || g.u320 || g.other;
    const fallbackAudioUrl = g.u128 && g.u320 ? g.u320 : "";
    if (!audioUrl) continue;
    items.push({
      id: `${sourceName}:${gk.slice(-48)}`,
      title: pageTitle || extractPostTitle("", audioUrl),
      artist: "",
      album: "",
      durationMs: 0,
      artworkUrl: "",
      webpageLink: webpageLink || "",
      audioUrl,
      fallbackAudioUrl,
      source: sourceName,
      isFullTrack: true
    });
  }
  return items;
}

export async function searchPersianMusicSites(query, limit = 8) {
  const q = field(query, 120);
  if (!q) return [];
  const headers = { "user-agent": BROWSER_UA, accept: "text/html,application/xhtml+xml,*/*;q=0.8" };

  const perSite = await Promise.all(
    PERSIAN_MUSIC_SITES.map(async (site) => {
      const searchUrl = `https://${site.host}/?s=${encodeURIComponent(q)}`;
      const html = await fetchTextSafe(searchUrl, headers, 4500);
      if (!html) return [];

      const directMp3s = extractMp3Urls(html);
      const postUrls = extractCandidatePostUrls(html, site.host);
      if (directMp3s.length) {
        return groupMp3Variants(directMp3s, site.name, postUrls[0] || searchUrl, "");
      }

      if (!postUrls.length) return [];
      const fromPosts = await Promise.all(
        postUrls.map(async (postUrl) => {
          const postHtml = await fetchTextSafe(postUrl, headers, 4000);
          if (!postHtml) return [];
          const mp3s = extractMp3Urls(postHtml);
          if (!mp3s.length) return [];
          return groupMp3Variants(mp3s, site.name, postUrl, extractPostTitle(postHtml, mp3s[0]));
        })
      );
      return fromPosts.flat();
    })
  );

  const flat = perSite.flat();
  const seen = new Set();
  const out = [];
  for (const item of flat) {
    const key = item.audioUrl.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(item);
    if (out.length >= limit) break;
  }
  return out;
}

export async function searchRadioJavan(query, limit = 8) {
  const q = field(query, 120);
  if (!q) return [];
  const encoded = encodeURIComponent(q);
  const headers = { accept: "application/json", "user-agent": RADIOJAVAN_UA };

  for (const host of RADIOJAVAN_HOSTS) {
    const json = await fetchJsonSafe(`${host}/api2/search?query=${encoded}`, headers);
    const mp3s = Array.isArray(json?.mp3s) ? json.mp3s : [];
    if (!mp3s.length) continue;
    const out = [];
    for (const item of mp3s.slice(0, limit)) {
      const id = item?.id != null ? String(item.id).trim() : "";
      const title = String(item?.song || item?.title || "").trim();
      if (!id || !title) continue;
      const artist = String(item?.artist || "").trim();
      const durationSec = Number(item?.duration) || 0;
      const durationMs = durationSec > 0 ? Math.round(durationSec * 1000) : 0;
      if (durationMs > 0 && durationMs < MIN_FULL_TRACK_MS) continue;
      const artworkUrl = [item?.photo, item?.photo_player].find((u) => typeof u === "string" && u.startsWith("http")) || "";
      const rawLink = typeof item?.link === "string" && item.link.startsWith("http") ? item.link : "";
      const webpageLink = rawLink || `https://www.radiojavan.com/mp3s/mp3/${encodeURIComponent(`${artist}-${title}`)}`;
      const audioUrl = /\.mp3(\?|$)/i.test(rawLink) ? rawLink : "";
      out.push({
        id,
        title,
        artist,
        album: "",
        durationMs,
        artworkUrl,
        webpageLink,
        audioUrl,
        source: "RadioJavan",
        isFullTrack: true
      });
    }
    if (out.length) return out;
  }
  return [];
}

export async function resolveRadioJavanMp3Url(songId, webpageLink = "") {
  const cleanId = String(songId || "").trim();
  const headers = { accept: "application/json", "user-agent": RADIOJAVAN_UA };
  if (cleanId) {
    for (const host of RADIOJAVAN_HOSTS) {
      const json = await fetchJsonSafe(`${host}/api2/mp3?id=${encodeURIComponent(cleanId)}`, headers);
      if (!json) continue;
      const candidates = [json.link, json.link_hq].filter((u) => typeof u === "string" && /^https?:\/\//i.test(u));
      const direct = candidates.find((u) => /\.mp3(\?|$)/i.test(u) || !u.includes("/mp3/"));
      if (direct) return direct;
      if (candidates.length) return candidates[0];
    }
  }
  if (webpageLink && webpageLink.includes("/mp3/")) {
    const slug = webpageLink.split("/mp3/").pop().split("?")[0].split("#")[0].trim();
    if (slug) {
      return `https://host2.rjmusicmedia.com/media/mp3/mp3-320/${slug}.mp3`;
    }
  }
  return "";
}

function pickOptimalSaavnAudioUrl(item) {
  const urls = Array.isArray(item?.downloadUrl) ? item.downloadUrl : [];
  const entries = urls
    .map((e) => {
      const url = typeof e?.url === "string" && /^https?:\/\//i.test(e.url) ? e.url : "";
      if (!url) return null;
      const qualityNum = Number(String(e?.quality || "").replace(/\D+/g, "")) || 0;
      return { url, qualityNum };
    })
    .filter(Boolean);

  // Prefer 160kbps -> 96kbps -> 320kbps -> 48kbps for Whisper speed + < 18 MB guarantee
  const preferredOrder = [160, 96, 320, 48];
  for (const target of preferredOrder) {
    const match = entries.find((e) => e.qualityNum === target);
    if (match) return match.url;
  }
  if (entries.length) return entries[0].url;
  return typeof item?.media_url === "string" && /^https?:\/\//i.test(item.media_url) ? item.media_url : "";
}

function pickBestSaavnImage(item) {
  const images = Array.isArray(item?.image) ? item.image : [];
  for (let i = images.length - 1; i >= 0; i--) {
    const u = images[i]?.url;
    if (typeof u === "string" && /^https?:\/\//i.test(u)) return u;
  }
  if (typeof item?.image === "string" && /^https?:\/\//i.test(item.image)) {
    return item.image.replace("150x150", "500x500");
  }
  return "";
}

export async function searchJioSaavn(query, limit = 8) {
  const q = field(query, 120);
  if (!q) return [];
  const encoded = encodeURIComponent(q);
  const clamped = Math.max(1, Math.min(20, limit));
  const endpoints = [
    `https://saavn.sumit.co/api/search/songs?query=${encoded}&limit=${clamped}`,
    `https://jiosaavn-api-privatecvc2.vercel.app/search/songs?query=${encoded}&limit=${clamped}`
  ];
  const headers = { accept: "application/json", "user-agent": "LogaRhythm/2.8.6" };

  for (const url of endpoints) {
    const json = await fetchJsonSafe(url, headers);
    const data = json?.data || json;
    const list = Array.isArray(data?.results)
      ? data.results
      : Array.isArray(data?.songs)
        ? data.songs
        : [];
    if (!list.length) continue;

    const out = [];
    for (const item of list) {
      const id = String(item?.id || "").trim();
      const title = decodeHtmlEntities(item?.name || item?.title || "");
      if (!id || !title) continue;
      const artist = decodeHtmlEntities(
        item?.primaryArtists ||
          (Array.isArray(item?.artists?.primary) ? item.artists.primary.map((a) => a?.name).filter(Boolean).join(", ") : "") ||
          item?.artist ||
          item?.singers ||
          ""
      );
      const album = decodeHtmlEntities(
        typeof item?.album === "string" ? item.album : item?.album?.name || ""
      );
      const durationSec = Number(item?.duration) || 0;
      const durationMs = durationSec > 0 ? Math.round(durationSec * 1000) : 0;
      if (durationMs > 0 && durationMs < MIN_FULL_TRACK_MS) continue;
      const audioUrl = pickOptimalSaavnAudioUrl(item);
      if (!audioUrl) continue;
      out.push({
        id,
        title,
        artist,
        album,
        durationMs,
        artworkUrl: pickBestSaavnImage(item),
        webpageLink: "",
        audioUrl,
        source: "JioSaavn",
        isFullTrack: true
      });
    }
    if (out.length) return out;
  }
  return [];
}

export async function searchDuckDuckGoMp3(query, limit = 4) {
  const q = field(query, 120);
  if (!q) return [];
  const headers = { "user-agent": BROWSER_UA, accept: "text/html,application/xhtml+xml,*/*;q=0.8" };
  const html = await fetchTextSafe(
    `https://html.duckduckgo.com/html/?q=${encodeURIComponent(`${q} mp3 download`)}`,
    headers,
    4000
  );
  if (!html) return [];

  const skipHosts = /(?:youtube\.com|youtu\.be|spotify\.com|music\.apple\.com|instagram\.com|facebook\.com|tiktok\.com|twitter\.com|x\.com|wikipedia\.org)/i;
  const pageUrls = [];
  const seenPages = new Set();

  const uddgRe = /[?&]uddg=([^&"']+)/gi;
  let m;
  while ((m = uddgRe.exec(html)) !== null && pageUrls.length < 3) {
    let target = "";
    try {
      target = decodeURIComponent(m[1]);
    } catch {
      continue;
    }
    if (!/^https?:\/\//i.test(target) || skipHosts.test(target)) continue;
    if (seenPages.has(target)) continue;
    seenPages.add(target);
    pageUrls.push(target);
  }
  if (pageUrls.length < 3) {
    const directRe = /class=["'][^"']*result__a[^"']*["'][^>]*href=["'](https?:\/\/[^"']+)["']/gi;
    while ((m = directRe.exec(html)) !== null && pageUrls.length < 3) {
      const target = decodeHtmlEntities(m[1]);
      if (skipHosts.test(target) || seenPages.has(target)) continue;
      seenPages.add(target);
      pageUrls.push(target);
    }
  }
  if (!pageUrls.length) return [];

  const perPage = await Promise.all(
    pageUrls.map(async (pageUrl) => {
      const pageHtml = await fetchTextSafe(pageUrl, headers, 3500);
      if (!pageHtml) return [];
      const mp3s = extractMp3Urls(pageHtml);
      if (!mp3s.length) return [];
      return groupMp3Variants(mp3s, "WebSearch", pageUrl, extractPostTitle(pageHtml, mp3s[0]));
    })
  );
  return perPage.flat().slice(0, limit);
}

export async function searchYouTubePiped(query, limit = 4) {
  const q = field(query, 120);
  if (!q) return [];
  const headers = { accept: "application/json", "user-agent": BROWSER_UA };
  for (const host of PIPED_HOSTS) {
    const json = await fetchJsonSafe(
      `${host}/search?q=${encodeURIComponent(q)}&filter=music_songs`,
      headers,
      3500
    );
    const items = Array.isArray(json?.items) ? json.items : [];
    if (!items.length) continue;
    const out = [];
    for (const item of items) {
      if (item?.type && item.type !== "stream") continue;
      const durSec = Number(item?.duration) || 0;
      if (durSec > 0 && durSec < 45) continue;
      const rawUrl = String(item?.url || "");
      const vMatch = /[?&]v=([a-zA-Z0-9_-]{6,})/.exec(rawUrl);
      const videoId = vMatch?.[1] || "";
      if (!videoId || !item?.title) continue;
      out.push({
        id: videoId,
        title: String(item.title).trim(),
        artist: String(item.uploaderName || "").trim(),
        album: "",
        durationMs: durSec > 0 ? Math.round(durSec * 1000) : 0,
        artworkUrl: typeof item.thumbnail === "string" ? item.thumbnail : "",
        webpageLink: `https://www.youtube.com/watch?v=${videoId}`,
        audioUrl: "",
        pipedHost: host,
        source: "YouTube",
        isFullTrack: true
      });
      if (out.length >= limit) break;
    }
    if (out.length) return out;
  }
  return [];
}

export async function resolvePipedAudioUrl(videoId, preferredHost = "") {
  const cleanId = String(videoId || "").trim();
  if (!cleanId) return "";
  const hosts = [...new Set([preferredHost, ...PIPED_HOSTS].filter(Boolean))];
  const headers = { accept: "application/json", "user-agent": BROWSER_UA };
  for (const host of hosts) {
    const json = await fetchJsonSafe(`${host}/streams/${encodeURIComponent(cleanId)}`, headers, 4500);
    const streams = Array.isArray(json?.audioStreams) ? json.audioStreams : [];
    const usable = streams
      .filter((s) => typeof s?.url === "string" && /^https?:\/\//i.test(s.url) && /^audio\/(mp4|webm)/i.test(String(s?.mimeType || "")))
      .map((s) => ({ url: s.url, bitrate: Number(s.bitrate) || 0 }));
    if (!usable.length) continue;
    const inRange = usable.filter((s) => s.bitrate >= 48_000 && s.bitrate <= 192_000);
    const pool = inRange.length ? inRange : usable;
    pool.sort((a, b) => Math.abs(a.bitrate - 128_000) - Math.abs(b.bitrate - 128_000));
    return pool[0].url;
  }
  return "";
}

export async function searchTrackAudio(query) {
  const q = field(query, 120);
  if (!q) return { items: [] };

  const [persianItems, rjItems, saavnItems, webItems, ytItems] = await Promise.all([
    searchPersianMusicSites(q, 8),
    searchRadioJavan(q, 5),
    searchJioSaavn(q, 5),
    searchDuckDuckGoMp3(q, 4),
    searchYouTubePiped(q, 4)
  ]);

  const items = [];
  const seen = new Set();
  for (const item of [...persianItems, ...rjItems, ...saavnItems, ...webItems, ...ytItems]) {
    if (item.durationMs > 0 && item.durationMs < MIN_FULL_TRACK_MS) continue;
    const key = item.audioUrl ? item.audioUrl.toLowerCase() : `${item.source}::${normKey(item.artist, item.title)}::${item.id}`;
    if (seen.has(key)) continue;
    seen.add(key);
    items.push(item);
  }
  return { items: items.slice(0, 16) };
}

export async function handleSearchLyricsAiAudio(url) {
  const q = url.searchParams.get("q") || "";
  if (!q.trim()) return adminJson({ error: "query required" }, 400);
  return adminJson(await searchTrackAudio(q));
}

async function fetchLrclibItems(query) {
  const q = field(query, 120);
  if (!q) return { items: [], error: "" };
  try {
    const init = { headers: { accept: "application/json", "user-agent": "LogaRhythm/AdminLyricsAI" } };
    const sig = timeoutSignal(4500);
    if (sig) init.signal = sig;
    const res = await fetch(`https://lrclib.net/api/search?q=${encodeURIComponent(q)}`, init);
    if (!res.ok) return { items: [], error: `LRCLIB HTTP ${res.status}` };
    const raw = await res.json();
    const items = (Array.isArray(raw) ? raw : [])
      .slice(0, 12)
      .map((r) => ({
        id: r.id,
        title: String(r.trackName || r.name || ""),
        artist: String(r.artistName || ""),
        album: String(r.albumName || ""),
        durationMs: Math.round((Number(r.duration) || 0) * 1000),
        syncedLyrics: String(r.syncedLyrics || ""),
        plainLyrics: String(r.plainLyrics || ""),
        synced: Boolean(r.syncedLyrics)
      }))
      .filter((r) => r.syncedLyrics || r.plainLyrics);
    return { items, error: "" };
  } catch (err) {
    return { items: [], error: String(err?.message || err) };
  }
}

export async function findLrclibBestMatch(title, artist = "", durationMs = 0) {
  const q = [artist, title].filter(Boolean).join(" ").trim();
  const { items } = await fetchLrclibItems(q);
  if (!items.length) return null;

  let best = null;
  let bestScore = -1;
  for (const item of items) {
    const score = scoreTrackMatch(item, title, artist, durationMs);
    if (score < 0.45) continue;
    const isBetter =
      score > bestScore + 0.02 ||
      (Math.abs(score - bestScore) <= 0.02 && item.synced && (!best || !best.synced));
    if (isBetter) {
      best = item;
      bestScore = score;
    }
  }
  return best;
}

export async function handleSearchLrclib(url) {
  const q = field(url.searchParams.get("q") || "", 120);
  if (!q) return adminJson({ error: "query required" }, 400);
  const { items, error } = await fetchLrclibItems(q);
  return adminJson(error ? { items, error } : { items });
}

function guessAudioMeta(url, contentType = "") {
  const ct = String(contentType || "").toLowerCase();
  const lower = String(url || "").toLowerCase();
  if (ct.includes("mp4") || ct.includes("m4a") || lower.includes(".m4a") || lower.includes(".mp4")) {
    return { filename: "track.m4a", mimeType: ct.startsWith("audio/") ? ct : "audio/mp4" };
  }
  if (ct.includes("wav") || lower.includes(".wav")) {
    return { filename: "track.wav", mimeType: "audio/wav" };
  }
  if (ct.includes("ogg") || lower.includes(".ogg")) {
    return { filename: "track.ogg", mimeType: "audio/ogg" };
  }
  return { filename: "track.mp3", mimeType: ct.startsWith("audio/") ? ct : "audio/mpeg" };
}

async function fetchSingleAudioUrl(url, source = "") {
  if (!url || !/^https?:\/\//i.test(url)) {
    return { ok: false, status: 0, error: "Invalid audio URL" };
  }
  const headers = {
    "user-agent": source === "RadioJavan" ? RADIOJAVAN_UA : BROWSER_UA,
    accept: "audio/*,*/*;q=0.8"
  };
  let res;
  try {
    res = await fetch(url, { headers, redirect: "follow" });
  } catch (err) {
    return { ok: false, status: 0, error: String(err?.message || err) };
  }
  if (!res.ok) {
    return { ok: false, status: res.status, error: `HTTP ${res.status}` };
  }
  const contentType = String(res.headers.get("content-type") || "").toLowerCase();
  if (contentType.includes("text/html") || contentType.includes("application/xhtml")) {
    return { ok: false, status: res.status, error: "Server returned HTML instead of audio" };
  }
  const declaredLen = Number(res.headers.get("content-length")) || 0;
  if (declaredLen > MAX_AUDIO_BYTES) {
    return { ok: false, status: 413, error: "Audio exceeds 18 MB limit", tooLarge: true };
  }
  const buf = await res.arrayBuffer();
  if (buf.byteLength > MAX_AUDIO_BYTES) {
    return { ok: false, status: 413, error: "Audio exceeds 18 MB limit", tooLarge: true };
  }
  if (buf.byteLength < MIN_AUDIO_BYTES) {
    return { ok: false, status: res.status, error: `Audio too small (${buf.byteLength} bytes)` };
  }
  const { filename, mimeType } = guessAudioMeta(url, contentType);
  return { ok: true, bytes: new Uint8Array(buf), filename, mimeType, sizeBytes: buf.byteLength };
}

export async function downloadFullAudioBytes(url, source = "") {
  const primary = await fetchSingleAudioUrl(url, source);
  if (primary.ok) return primary;

  // For RadioJavan 320kbps URLs that 404 or exceed 18 MB, automatically try mp3-128 variant
  if (
    source === "RadioJavan" &&
    /mp3-320/i.test(String(url || "")) &&
    (primary.status === 404 || primary.tooLarge)
  ) {
    const fallback128 = String(url).replace(/mp3-320/i, "mp3-128");
    const retry = await fetchSingleAudioUrl(fallback128, source);
    if (retry.ok) return retry;
    return { ok: false, status: retry.status, error: `${primary.error}; 128k retry: ${retry.error}` };
  }
  return primary;
}

export async function transcribeWithGroqWhisper({
  apiKey,
  model = DEFAULT_GROQ_MODEL,
  audioBytes,
  filename = "audio.mp3",
  mimeType = "audio/mpeg",
  language = ""
}) {
  if (!apiKey) throw new Error("Groq API key is not configured");
  const form = new FormData();
  const blob = new Blob([audioBytes], { type: mimeType || "audio/mpeg" });
  form.append("file", blob, filename || "audio.mp3");
  form.append("model", model);
  form.append("response_format", "verbose_json");
  form.append("timestamp_granularities[]", "segment");
  if (language && (language === "fa" || language === "en")) {
    form.append("language", language);
  }

  const res = await fetch("https://api.groq.com/openai/v1/audio/transcriptions", {
    method: "POST",
    headers: { authorization: `Bearer ${apiKey}` },
    body: form
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    const err = new Error(`Groq Whisper HTTP ${res.status}: ${errText.slice(0, 240)}`);
    err.status = res.status;
    throw err;
  }
  const data = await res.json();
  const rawLrc = segmentsToLrc(data?.segments);
  const text = String(data?.text || "").trim();
  return { rawLrc: rawLrc || text, text };
}

export async function refineWithGeminiOrdered({ apiKeys, models, prompt }) {
  const attempts = [];
  if (!apiKeys || !apiKeys.length) {
    throw new Error("No Gemini API keys configured");
  }
  const modelList = models && models.length ? models : DEFAULT_GEMINI_MODELS;

  for (const model of modelList) {
    for (let keyIdx = 0; keyIdx < apiKeys.length; keyIdx++) {
      const key = apiKeys[keyIdx];
      const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(key)}`;
      try {
        const res = await fetch(endpoint, {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({
            contents: [{ parts: [{ text: prompt }] }],
            generationConfig: { temperature: 0.2 }
          })
        });
        if (!res.ok) {
          const errText = await res.text().catch(() => "");
          attempts.push({ model, keyIdx: keyIdx + 1, status: res.status, error: errText.slice(0, 140) });
          continue;
        }
        const data = await res.json();
        const text = data?.candidates?.[0]?.content?.parts
          ?.map((p) => p?.text || "")
          .join("")
          .trim()
          .replace(/^```(?:lrc|text)?\s*/i, "")
          .replace(/\s*```$/i, "")
          .trim();
        if (!text) {
          attempts.push({ model, keyIdx: keyIdx + 1, status: 200, error: "empty response" });
          continue;
        }
        attempts.push({ model, keyIdx: keyIdx + 1, status: 200, ok: true });
        return { text, modelUsed: model, attempts };
      } catch (err) {
        attempts.push({ model, keyIdx: keyIdx + 1, status: 0, error: String(err?.message || err).slice(0, 140) });
      }
    }
  }
  const summary = attempts.map((a) => `${a.model}#${a.keyIdx}:${a.status}`).join(", ");
  const err = new Error(`All Gemini models failed (${summary})`);
  err.attempts = attempts;
  throw err;
}

function decodeBase64ToBytes(b64) {
  const clean = String(b64 || "").replace(/^data:[^;]+;base64,/, "").trim();
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function buildGeminiPrompt({ mode, title, artist, rawWhisperLrc, existingLyrics }) {
  const meta = `${artist ? `${artist} — ` : ""}${title}`;
  if (mode === "gemini_align") {
    return [
      `You are an expert LRC lyrics editor. Align the EXISTING LYRICS to the WHISPER TIMESTAMPS for "${meta}".`,
      `Rules:`,
      `- Keep the exact wording/spelling from EXISTING LYRICS (do NOT invent or translate words).`,
      `- Preserve valid [mm:ss.xx] timestamps from WHISPER TIMESTAMPS, interpolating smoothly if needed.`,
      `- Output ONLY the final LRC lines, with no markdown fences, notes, or commentary.`,
      ``,
      `WHISPER TIMESTAMPS:`,
      rawWhisperLrc,
      ``,
      `EXISTING LYRICS:`,
      existingLyrics
    ].join("\n");
  }
  if (mode === "gemini_clean") {
    return [
      `You are an expert LRC lyrics editor for "${meta}".`,
      `Clean up spelling, punctuation, Persian half-spaces (ZWNJ), and line breaks in the lyrics below.`,
      `Keep any existing [mm:ss.xx] timestamps strictly intact. If there are no timestamps, output clean plain lines.`,
      `Output ONLY the cleaned lyrics, with no markdown fences or commentary.`,
      ``,
      existingLyrics
    ].join("\n");
  }
  return [
    `You are an expert LRC lyrics editor for "${meta}".`,
    `Fix transcription mistakes, Persian half-spaces (ZWNJ), spelling, and natural verse line breaks in this Whisper LRC draft.`,
    `Keep all [mm:ss.xx] timestamps accurate and in ascending order. Remove hallucinated/repeated noise lines.`,
    `Output ONLY the final LRC lines, with no markdown fences, notes, or commentary.`,
    ``,
    rawWhisperLrc
  ].join("\n");
}

async function persistAutoResult(env, { saveMode, title, artist, album, durationMs, lrcContent, submissionId }) {
  if (saveMode === "publish" && lrcContent.length >= 16) {
    const trackKey = normalizeLyricsTrackKey(title, artist);
    await upsertLiveLyric(env, {
      trackKey,
      title,
      artist,
      album,
      durationMs,
      lrcContent,
      source: "ai_auto",
      locked: 1,
      adminEdited: true
    });
    if (submissionId > 0) {
      await env.DB.prepare(
        `UPDATE lyrics_submissions SET status = 'approved', reviewed_at_ms = ?1, review_note = 'ai_auto' WHERE id = ?2`
      ).bind(Date.now(), submissionId).run();
    }
    return "publish";
  }
  if (saveMode === "queue" && lrcContent.length >= 16) {
    await insertLyricsSubmission(env, {
      title,
      artist,
      album,
      durationMs,
      lrcContent,
      source: "ai_auto",
      submitterHash: "ai_auto",
      allowAutoApprove: false
    });
    return "queue";
  }
  return "none";
}

export async function handleLyricsAiAutoTrack(request, env) {
  const db = env.DB;
  const parsed = await parseAdminBody(request, 256 * 1024);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const title = field(b.title, 120);
  const artist = field(b.artist, 120);
  const album = field(b.album, 120);
  const durationMs = Math.max(0, Number(b.durationMs) || 0);
  const existingLyrics = sanitizeMultiline(b.existingLyrics || "", 32000);
  const language = field(b.language || "", 8).toLowerCase();
  const saveMode = ["none", "queue", "publish"].includes(b.saveMode) ? b.saveMode : "none";
  const skipLrclib = Boolean(b.skipLrclib);
  const submissionId = Number.isInteger(Number(b.submissionId)) && Number(b.submissionId) > 0 ? Number(b.submissionId) : 0;

  if (!title) return adminJson({ error: "title is required" }, 400);
  const cfg = await getAiConfigRaw(db);

  let lrcContent = "";
  let rawWhisperLrc = "";
  let audioSource = "";
  let downloadedUrl = "";
  let matchedTrack = null;
  let modelUsed = "";
  let attempts = [];
  let geminiFallbackFailed = false;
  let referencePlainLyrics = "";

  // 1. Existing synced LRC fast-path
  if (existingLyrics && hasLrcTimestamps(existingLyrics)) {
    lrcContent = existingLyrics;
    audioSource = "Existing LRC";
    if (cfg.geminiApiKeys.length > 0) {
      try {
        const refined = await refineWithGeminiOrdered({
          apiKeys: cfg.geminiApiKeys,
          models: cfg.geminiModels,
          prompt: buildGeminiPrompt({ mode: "gemini_clean", title, artist, existingLyrics })
        });
        lrcContent = refined.text;
        attempts = refined.attempts;
        modelUsed = refined.modelUsed;
      } catch (err) {
        geminiFallbackFailed = true;
        attempts = err?.attempts || [];
      }
    }
    const savedAs = await persistAutoResult(env, { saveMode, title, artist, album, durationMs, lrcContent, submissionId });
    await recordAudit(db, "lyrics_ai_auto", `${artist}::${title}`, `src=${audioSource},save=${savedAs}`);
    return adminJson({
      ok: true,
      lrcContent,
      rawWhisperLrc,
      audioSource,
      audioUrl: downloadedUrl,
      matchedTrack,
      modelUsed,
      attempts,
      synced: hasLrcTimestamps(lrcContent),
      savedAs,
      geminiFallbackFailed
    });
  }

  // 2. LRCLIB fast-path (skip audio download & Whisper if synced lyrics already exist!)
  if (!skipLrclib && !existingLyrics) {
    const lrcMatch = await findLrclibBestMatch(title, artist, durationMs);
    if (lrcMatch) {
      if (lrcMatch.syncedLyrics && hasLrcTimestamps(lrcMatch.syncedLyrics)) {
        lrcContent = lrcMatch.syncedLyrics;
        audioSource = "LRCLIB (Synced)";
        matchedTrack = { title: lrcMatch.title, artist: lrcMatch.artist, durationMs: lrcMatch.durationMs, source: "LRCLIB" };
        if (cfg.geminiApiKeys.length > 0) {
          try {
            const refined = await refineWithGeminiOrdered({
              apiKeys: cfg.geminiApiKeys,
              models: cfg.geminiModels,
              prompt: buildGeminiPrompt({ mode: "gemini_clean", title, artist, existingLyrics: lrcMatch.syncedLyrics })
            });
            lrcContent = refined.text;
            attempts = refined.attempts;
            modelUsed = `LRCLIB → ${refined.modelUsed}`;
          } catch (err) {
            geminiFallbackFailed = true;
            attempts = err?.attempts || [];
            modelUsed = "LRCLIB";
          }
        } else {
          modelUsed = "LRCLIB";
        }
        const savedAs = await persistAutoResult(env, {
          saveMode,
          title,
          artist,
          album: album || lrcMatch.album || "",
          durationMs: durationMs || lrcMatch.durationMs || 0,
          lrcContent,
          submissionId
        });
        await recordAudit(db, "lyrics_ai_auto", `${artist}::${title}`, `src=${audioSource},save=${savedAs}`);
        return adminJson({
          ok: true,
          lrcContent,
          rawWhisperLrc,
          audioSource,
          matchedTrack,
          modelUsed,
          attempts,
          synced: hasLrcTimestamps(lrcContent),
          savedAs,
          geminiFallbackFailed
        });
      }
      if (lrcMatch.plainLyrics) {
        referencePlainLyrics = lrcMatch.plainLyrics;
      }
    }
  }

  // 3. Full-track audio search & download (RadioJavan + JioSaavn)
  const fullQuery = [artist, title].filter(Boolean).join(" ").trim();
  let searchRes = await searchTrackAudio(fullQuery);
  if (!searchRes.items.length && artist) {
    searchRes = await searchTrackAudio(title);
  }

  const ranked = (searchRes.items || [])
    .map((item) => ({ item, score: scoreTrackMatch(item, title, artist, durationMs) }))
    .filter((x) => x.score >= 0.35)
    .sort((a, b) => b.score - a.score)
    .slice(0, 3);

  const triedSources = [];
  let downloaded = null;
  let picked = null;

  for (const { item } of ranked) {
    let url = item.audioUrl || "";
    if (!url && item.source === "RadioJavan") {
      url = await resolveRadioJavanMp3Url(item.id, item.webpageLink);
    } else if (!url && item.source === "YouTube") {
      url = await resolvePipedAudioUrl(item.id, item.pipedHost || "");
    }
    if (!url) {
      triedSources.push(`${item.source}:${item.title} (no direct URL)`);
      continue;
    }
    let dl = await downloadFullAudioBytes(url, item.source);
    if (dl.ok) {
      downloaded = dl;
      downloadedUrl = url;
      picked = item;
      break;
    }
    if (item.fallbackAudioUrl && item.fallbackAudioUrl !== url) {
      dl = await downloadFullAudioBytes(item.fallbackAudioUrl, item.source);
      if (dl.ok) {
        downloaded = dl;
        downloadedUrl = item.fallbackAudioUrl;
        picked = item;
        break;
      }
      triedSources.push(`${item.source}:${item.title} (${dl.error})`);
      continue;
    }
    triedSources.push(`${item.source}:${item.title} (${dl.error})`);
  }

  if (downloaded && picked) {
    if (!cfg.groqApiKey) {
      return adminJson({ error: "Groq API key is not configured yet" }, 400);
    }
    try {
      const whisper = await transcribeWithGroqWhisper({
        apiKey: cfg.groqApiKey,
        model: cfg.groqModel,
        audioBytes: downloaded.bytes,
        filename: downloaded.filename,
        mimeType: downloaded.mimeType,
        language
      });
      rawWhisperLrc = whisper.rawLrc;
      lrcContent = rawWhisperLrc;
      audioSource = picked.source;
      matchedTrack = {
        title: picked.title,
        artist: picked.artist,
        durationMs: picked.durationMs,
        source: picked.source,
        sizeBytes: downloaded.sizeBytes
      };
      modelUsed = cfg.groqModel;
    } catch (err) {
      if (err?.status === 429) {
        return adminJson({
          ok: false,
          quotaExhausted: true,
          error: String(err?.message || err),
          audioSource: picked.source
        });
      }
      return adminJson({
        ok: false,
        error: String(err?.message || err),
        audioSource: picked.source
      }, 502);
    }

    const alignSource = existingLyrics || referencePlainLyrics;
    if (cfg.geminiApiKeys.length > 0 && rawWhisperLrc) {
      try {
        const prompt = buildGeminiPrompt({
          mode: alignSource ? "gemini_align" : "transcribe_and_clean",
          title,
          artist,
          rawWhisperLrc,
          existingLyrics: alignSource
        });
        const refined = await refineWithGeminiOrdered({
          apiKeys: cfg.geminiApiKeys,
          models: cfg.geminiModels,
          prompt
        });
        lrcContent = refined.text;
        attempts = refined.attempts;
        modelUsed = `${cfg.groqModel} → ${refined.modelUsed}`;
      } catch (err) {
        geminiFallbackFailed = true;
        attempts = err?.attempts || [];
        lrcContent = rawWhisperLrc;
      }
    }

    const savedAs = await persistAutoResult(env, {
      saveMode,
      title,
      artist,
      album: album || picked.album || "",
      durationMs: durationMs || picked.durationMs || 0,
      lrcContent,
      submissionId
    });
    await recordAudit(db, "lyrics_ai_auto", `${artist}::${title}`, `src=${audioSource},model=${modelUsed},save=${savedAs}`);
    return adminJson({
      ok: true,
      lrcContent,
      rawWhisperLrc,
      audioSource,
      audioUrl: downloadedUrl,
      matchedTrack,
      modelUsed,
      attempts,
      synced: hasLrcTimestamps(lrcContent),
      savedAs,
      geminiFallbackFailed
    });
  }

  // 4. Fallback to LRCLIB plain lyrics if no audio source worked
  if (referencePlainLyrics) {
    lrcContent = referencePlainLyrics;
    audioSource = "LRCLIB (Plain)";
    modelUsed = "LRCLIB";
    if (cfg.geminiApiKeys.length > 0) {
      try {
        const refined = await refineWithGeminiOrdered({
          apiKeys: cfg.geminiApiKeys,
          models: cfg.geminiModels,
          prompt: buildGeminiPrompt({ mode: "gemini_clean", title, artist, existingLyrics: referencePlainLyrics })
        });
        lrcContent = refined.text;
        attempts = refined.attempts;
        modelUsed = `LRCLIB → ${refined.modelUsed}`;
      } catch (err) {
        geminiFallbackFailed = true;
        attempts = err?.attempts || [];
      }
    }
    const savedAs = await persistAutoResult(env, { saveMode, title, artist, album, durationMs, lrcContent, submissionId });
    await recordAudit(db, "lyrics_ai_auto", `${artist}::${title}`, `src=${audioSource},save=${savedAs}`);
    return adminJson({
      ok: true,
      lrcContent,
      rawWhisperLrc,
      audioSource,
      audioUrl: downloadedUrl,
      matchedTrack,
      modelUsed,
      attempts,
      synced: hasLrcTimestamps(lrcContent),
      savedAs,
      geminiFallbackFailed
    });
  }

  return adminJson({
    ok: false,
    notFound: true,
    error: "آهنگ کامل در LRCLIB، سایت‌های موزیک ایرانی، جست‌وجوی وب، یوتیوب، RadioJavan و JioSaavn پیدا نشد",
    triedSources
  });
}

export async function handleLyricsAiGenerate(request, db) {
  const parsed = await parseAdminBody(request, MAX_BODY_AI);
  if (parsed.error) return parsed.error;
  const b = parsed.data || {};
  const title = field(b.title, 120);
  const artist = field(b.artist, 120);
  const mode = ["transcribe_and_clean", "whisper_only", "gemini_clean", "gemini_align"].includes(b.mode)
    ? b.mode
    : "transcribe_and_clean";
  const language = field(b.language || "", 8).toLowerCase();
  const existingLyrics = sanitizeMultiline(b.existingLyrics || "", 32000);
  let audioUrl = field(b.audioUrl || "", 1000);
  const songId = field(b.songId || "", 120);
  const source = field(b.source || "", 40);
  const webpageLink = field(b.webpageLink || "", 500);
  const audioBase64 = typeof b.audioBase64 === "string" ? b.audioBase64 : "";
  const audioMime = field(b.audioMime || "audio/mpeg", 64);

  if (!title) return adminJson({ error: "title is required" }, 400);
  const cfg = await getAiConfigRaw(db);

  const needsWhisper = mode === "whisper_only" || mode === "transcribe_and_clean" || mode === "gemini_align";
  let rawWhisperLrc = "";
  let attempts = [];
  let modelUsed = "";

  if (needsWhisper) {
    if (!cfg.groqApiKey) {
      return adminJson({ error: "Groq API key is not configured yet" }, 400);
    }
    let audioBytes = null;
    let filename = "track.mp3";
    let mime = audioMime || "audio/mpeg";
    if (audioBase64) {
      audioBytes = decodeBase64ToBytes(audioBase64);
      if (audioBytes.byteLength > MAX_AUDIO_BYTES) {
        return adminJson({ error: "Audio file exceeds 18 MB limit" }, 413);
      }
      if (mime.includes("m4a") || mime.includes("mp4")) filename = "track.m4a";
      else if (mime.includes("wav")) filename = "track.wav";
      else if (mime.includes("ogg")) filename = "track.ogg";
    } else {
      if (!audioUrl && songId && source === "RadioJavan") {
        audioUrl = await resolveRadioJavanMp3Url(songId, webpageLink);
      } else if (!audioUrl && songId && source === "YouTube") {
        audioUrl = await resolvePipedAudioUrl(songId, field(b.pipedHost || "", 200));
      }
      if (!audioUrl) {
        return adminJson({ error: "Provide an audio URL, pick a RadioJavan/JioSaavn track, or upload a full audio file" }, 400);
      }
      if (!/^https?:\/\//i.test(audioUrl)) {
        return adminJson({ error: "audioUrl must start with https:// or http://" }, 400);
      }
      const dl = await downloadFullAudioBytes(audioUrl, source);
      if (!dl.ok) {
        const hint = dl.status === 403
          ? " — سرور مبدا دانلود مستقیم از ورکر را مسدود کرده (۴۰۳). از دکمه «ساخت خودکار» یا آپلود فایل استفاده کن."
          : "";
        return adminJson({ error: `Failed to fetch full audio (${dl.error})${hint}` }, dl.tooLarge ? 413 : 400);
      }
      audioBytes = dl.bytes;
      filename = dl.filename;
      mime = dl.mimeType;
    }

    try {
      const whisper = await transcribeWithGroqWhisper({
        apiKey: cfg.groqApiKey,
        model: cfg.groqModel,
        audioBytes,
        filename,
        mimeType: mime,
        language
      });
      rawWhisperLrc = whisper.rawLrc;
      modelUsed = cfg.groqModel;
    } catch (err) {
      return adminJson({ error: String(err?.message || err) }, 502);
    }
  }

  let lrcContent = rawWhisperLrc || existingLyrics;
  if (mode === "gemini_clean" && !existingLyrics) {
    return adminJson({ error: "existingLyrics is required for Gemini clean mode" }, 400);
  }
  if (mode === "gemini_align" && !existingLyrics) {
    return adminJson({ error: "existingLyrics is required for Gemini align mode" }, 400);
  }

  if (mode !== "whisper_only") {
    try {
      const prompt = buildGeminiPrompt({ mode, title, artist, rawWhisperLrc, existingLyrics });
      const refined = await refineWithGeminiOrdered({
        apiKeys: cfg.geminiApiKeys,
        models: cfg.geminiModels,
        prompt
      });
      lrcContent = refined.text;
      attempts = refined.attempts;
      modelUsed = needsWhisper ? `${cfg.groqModel} → ${refined.modelUsed}` : refined.modelUsed;
    } catch (err) {
      return adminJson({
        error: String(err?.message || err),
        rawWhisperLrc,
        attempts: err?.attempts || []
      }, 502);
    }
  }

  await recordAudit(db, "lyrics_ai_generate", `${artist}::${title}`, `mode=${mode},model=${modelUsed}`);
  return adminJson({
    ok: true,
    lrcContent,
    rawWhisperLrc,
    modelUsed,
    attempts,
    synced: hasLrcTimestamps(lrcContent)
  });
}
