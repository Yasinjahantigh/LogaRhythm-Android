#!/usr/bin/env node
/**
 * Local PC batch lyrics pipeline companion script (Node 20+, zero npm dependencies).
 *
 * Fetches missing/requested songs from `/admin/api/lyrics/pipeline/queue`,
 * resolves synced lyrics via LRCLIB or downloads FULL audio via:
 *   1) RadioJavan (Persian 320/128kbps MP3)
 *   2) JioSaavn (160/96/320kbps M4A/MP4)
 *   3) yt-dlp fallback (if installed in PATH) for YouTube-only tracks
 * Transcribes with Groq Whisper (`whisper-large-v3-turbo`), refines/aligns with
 * ordered Google Gemini models, and submits to `/admin/api/lyrics/pipeline/submit`.
 *
 * Required env vars:
 *   ADMIN_TOKEN      - Worker ADMIN_TOKEN Bearer secret
 *   GROQ_API_KEY     - Groq API key (for Whisper transcription)
 * Optional env vars:
 *   WORKER_URL       - default: https://logarhythm-installs.yasinjahantigh.workers.dev
 *   GEMINI_API_KEYS  - comma/newline separated Gemini API keys
 *   GEMINI_MODELS    - comma/newline separated model priority list
 *   BATCH_LIMIT      - max tracks per run (default: 50)
 *   LANGUAGE         - optional Whisper language hint ("fa" or "en")
 */

import { execFile } from "node:child_process";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);

const WORKER_URL = (process.env.WORKER_URL || "https://logarhythm-installs.yasinjahantigh.workers.dev").replace(/\/+$/, "");
const ADMIN_TOKEN = (process.env.ADMIN_TOKEN || "").trim();
const GROQ_API_KEY = (process.env.GROQ_API_KEY || "").trim();
const GROQ_MODEL = (process.env.GROQ_MODEL || "whisper-large-v3-turbo").trim();
const GEMINI_API_KEYS = (process.env.GEMINI_API_KEYS || "").split(/[\r\n,]+/).map((s) => s.trim()).filter(Boolean);
const GEMINI_MODELS = (process.env.GEMINI_MODELS || "gemini-2.5-flash,gemini-2.5-flash-lite,gemini-2.0-flash,gemini-1.5-flash")
  .split(/[\r\n,]+/)
  .map((s) => s.trim())
  .filter(Boolean);
const BATCH_LIMIT = Math.max(1, Math.min(500, Number(process.env.BATCH_LIMIT || 50)));
const LANGUAGE = (process.env.LANGUAGE || "").trim().toLowerCase();

const RADIOJAVAN_HOSTS = ["https://api.radiojavan.com", "https://api-2.radiojavan.com", "https://rj.app"];
const RADIOJAVAN_UA = "Radio Javan/10.7.6 (Android; Android OS 14; en)";
const MIN_FULL_TRACK_MS = 45_000;
const MIN_AUDIO_BYTES = 150_000;
const MAX_AUDIO_BYTES = 24 * 1024 * 1024;
const LRC_RE = /\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]/;

if (!ADMIN_TOKEN) {
  console.error("ERROR: ADMIN_TOKEN env var is required.");
  process.exit(1);
}

function norm(text) {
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

function formatLrcTime(seconds) {
  const s = Math.max(0, Number(seconds) || 0);
  const m = Math.floor(s / 60);
  const sec = Math.floor(s % 60);
  const cs = Math.floor((s - Math.floor(s)) * 100);
  return `[${String(m).padStart(2, "0")}:${String(sec).padStart(2, "0")}.${String(cs).padStart(2, "0")}]`;
}

function scoreMatch(candidate, title, artist = "") {
  const dur = Number(candidate?.durationMs) || 0;
  if (dur > 0 && dur < MIN_FULL_TRACK_MS) return -1;
  const ct = norm(candidate?.title);
  const tt = norm(title);
  if (!ct || !tt) return 0;
  let score = ct === tt ? 0.7 : ct.includes(tt) || tt.includes(ct) ? 0.55 : 0;
  if (score === 0) {
    const a = new Set(tt.split(" "));
    const b = ct.split(" ");
    const hit = b.filter((t) => a.has(t)).length;
    score = (hit / Math.max(a.size, b.length)) * 0.65;
  }
  const ta = norm(artist);
  const ca = norm(candidate?.artist);
  if (ta && ca) {
    if (ca === ta || ca.includes(ta) || ta.includes(ca)) score += 0.3;
  }
  return score;
}

async function fetchJson(url, headers = {}) {
  try {
    const res = await fetch(url, { headers, redirect: "follow" });
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  }
}

async function findLrclib(title, artist) {
  const q = [artist, title].filter(Boolean).join(" ").trim();
  const data = await fetchJson(`https://lrclib.net/api/search?q=${encodeURIComponent(q)}`, {
    accept: "application/json",
    "user-agent": "LogaRhythm/LyricsPipeline"
  });
  if (!Array.isArray(data)) return null;
  let best = null;
  let bestScore = -1;
  for (const r of data.slice(0, 12)) {
    const cand = {
      title: r.trackName || r.name || "",
      artist: r.artistName || "",
      durationMs: Math.round((Number(r.duration) || 0) * 1000),
      syncedLyrics: String(r.syncedLyrics || ""),
      plainLyrics: String(r.plainLyrics || "")
    };
    if (!cand.syncedLyrics && !cand.plainLyrics) continue;
    const s = scoreMatch(cand, title, artist);
    if (s < 0.45) continue;
    if (s > bestScore || (s === bestScore && cand.syncedLyrics && !best?.syncedLyrics)) {
      best = cand;
      bestScore = s;
    }
  }
  return best;
}

async function searchRadioJavan(q) {
  const headers = { accept: "application/json", "user-agent": RADIOJAVAN_UA };
  for (const host of RADIOJAVAN_HOSTS) {
    const json = await fetchJson(`${host}/api2/search?query=${encodeURIComponent(q)}`, headers);
    const mp3s = Array.isArray(json?.mp3s) ? json.mp3s : [];
    if (!mp3s.length) continue;
    return mp3s.slice(0, 6).map((item) => ({
      id: String(item.id || ""),
      title: String(item.song || item.title || ""),
      artist: String(item.artist || ""),
      durationMs: Math.round((Number(item.duration) || 0) * 1000),
      webpageLink: String(item.link || ""),
      audioUrl: /\.mp3(\?|$)/i.test(String(item.link || "")) ? String(item.link) : "",
      source: "RadioJavan"
    }));
  }
  return [];
}

async function resolveRadioJavanUrl(item) {
  if (item.audioUrl) return item.audioUrl;
  const headers = { accept: "application/json", "user-agent": RADIOJAVAN_UA };
  for (const host of RADIOJAVAN_HOSTS) {
    const json = await fetchJson(`${host}/api2/mp3?id=${encodeURIComponent(item.id)}`, headers);
    const link = [json?.link, json?.link_hq].find((u) => typeof u === "string" && /^https?:\/\//i.test(u));
    if (link) return link;
  }
  if (item.webpageLink && item.webpageLink.includes("/mp3/")) {
    const slug = item.webpageLink.split("/mp3/").pop().split("?")[0].split("#")[0];
    if (slug) return `https://host2.rjmusicmedia.com/media/mp3/mp3-320/${slug}.mp3`;
  }
  return "";
}

async function searchJioSaavn(q) {
  const headers = { accept: "application/json", "user-agent": "LogaRhythm/2.8.6" };
  for (const url of [
    `https://saavn.dev/api/search/songs?query=${encodeURIComponent(q)}&limit=6`,
    `https://saavn.me/search/songs?query=${encodeURIComponent(q)}&limit=6`
  ]) {
    const json = await fetchJson(url, headers);
    const list = json?.data?.results || json?.data?.songs || [];
    if (!Array.isArray(list) || !list.length) continue;
    return list
      .map((item) => {
        const urls = Array.isArray(item.downloadUrl) ? item.downloadUrl : [];
        const pick = (kbps) => urls.find((e) => Number(String(e?.quality || "").replace(/\D+/g, "")) === kbps)?.url;
        const audioUrl = pick(160) || pick(96) || pick(320) || pick(48) || item.media_url || "";
        return {
          id: String(item.id || ""),
          title: String(item.name || item.title || ""),
          artist: String(item.primaryArtists || item.artist || ""),
          durationMs: Math.round((Number(item.duration) || 0) * 1000),
          audioUrl,
          source: "JioSaavn"
        };
      })
      .filter((x) => x.audioUrl);
  }
  return [];
}

async function downloadAudioBuffer(url, source) {
  const tryFetch = async (u) => {
    const res = await fetch(u, {
      headers: { "user-agent": source === "RadioJavan" ? RADIOJAVAN_UA : "Mozilla/5.0", accept: "audio/*,*/*" },
      redirect: "follow"
    });
    if (!res.ok) return null;
    const ct = String(res.headers.get("content-type") || "").toLowerCase();
    if (ct.includes("text/html")) return null;
    const buf = Buffer.from(await res.arrayBuffer());
    if (buf.length < MIN_AUDIO_BYTES || buf.length > MAX_AUDIO_BYTES) return null;
    const filename = ct.includes("mp4") || u.toLowerCase().includes(".m4a") ? "track.m4a" : "track.mp3";
    return { buf, filename, mimeType: ct.startsWith("audio/") ? ct : "audio/mpeg" };
  };
  let out = await tryFetch(url);
  if (!out && source === "RadioJavan" && /mp3-320/i.test(url)) {
    out = await tryFetch(url.replace(/mp3-320/i, "mp3-128"));
  }
  return out;
}

async function downloadWithYtDlp(query) {
  const dir = await mkdtemp(join(tmpdir(), "lr-ytdlp-"));
  try {
    const outTpl = join(dir, "track.%(ext)s");
    await execFileAsync(
      "yt-dlp",
      [
        `ytsearch1:${query}`,
        "-f",
        "bestaudio/best",
        "-x",
        "--audio-format",
        "mp3",
        "--audio-quality",
        "128K",
        "--max-filesize",
        "24M",
        "--no-playlist",
        "-o",
        outTpl
      ],
      { timeout: 120_000 }
    );
    const buf = await readFile(join(dir, "track.mp3"));
    if (buf.length < MIN_AUDIO_BYTES || buf.length > MAX_AUDIO_BYTES) return null;
    return { buf, filename: "track.mp3", mimeType: "audio/mpeg" };
  } catch {
    return null;
  } finally {
    await rm(dir, { recursive: true, force: true }).catch(() => {});
  }
}

async function transcribeGroq(audio) {
  if (!GROQ_API_KEY) throw new Error("GROQ_API_KEY is not set");
  const form = new FormData();
  form.append("file", new Blob([audio.buf], { type: audio.mimeType }), audio.filename);
  form.append("model", GROQ_MODEL);
  form.append("response_format", "verbose_json");
  form.append("timestamp_granularities[]", "segment");
  if (LANGUAGE === "fa" || LANGUAGE === "en") form.append("language", LANGUAGE);
  const res = await fetch("https://api.groq.com/openai/v1/audio/transcriptions", {
    method: "POST",
    headers: { authorization: `Bearer ${GROQ_API_KEY}` },
    body: form
  });
  if (!res.ok) throw new Error(`Groq HTTP ${res.status}: ${(await res.text()).slice(0, 180)}`);
  const data = await res.json();
  const segs = Array.isArray(data?.segments) ? data.segments : [];
  const lrc = segs
    .map((s) => `${formatLrcTime(s.start || 0)} ${String(s.text || "").replace(/\s+/g, " ").trim()}`)
    .filter((l) => !l.endsWith(" "))
    .join("\n");
  return lrc || String(data?.text || "").trim();
}

async function refineGemini(prompt) {
  if (!GEMINI_API_KEYS.length) return null;
  for (const model of GEMINI_MODELS) {
    for (const key of GEMINI_API_KEYS) {
      try {
        const res = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(key)}`,
          {
            method: "POST",
            headers: { "content-type": "application/json" },
            body: JSON.stringify({
              contents: [{ parts: [{ text: prompt }] }],
              generationConfig: { temperature: 0.2 }
            })
          }
        );
        if (!res.ok) continue;
        const data = await res.json();
        const text = data?.candidates?.[0]?.content?.parts
          ?.map((p) => p?.text || "")
          .join("")
          .trim()
          .replace(/^```(?:lrc|text)?\s*/i, "")
          .replace(/\s*```$/i, "")
          .trim();
        if (text) return { text, model };
      } catch {
        // try next model/key
      }
    }
  }
  return null;
}

async function hasYtDlp() {
  try {
    await execFileAsync("yt-dlp", ["--version"], { timeout: 5000 });
    return true;
  } catch {
    return false;
  }
}

async function main() {
  const ytDlpAvailable = await hasYtDlp();
  console.log(`Worker: ${WORKER_URL}`);
  console.log(`yt-dlp available: ${ytDlpAvailable ? "yes" : "no"} | Gemini keys: ${GEMINI_API_KEYS.length} | Groq: ${Boolean(GROQ_API_KEY)}`);

  const qRes = await fetch(`${WORKER_URL}/admin/api/lyrics/pipeline/queue`, {
    headers: { authorization: `Bearer ${ADMIN_TOKEN}` }
  });
  if (!qRes.ok) {
    console.error(`Failed to fetch queue: HTTP ${qRes.status} ${await qRes.text()}`);
    process.exit(1);
  }
  const queueData = await qRes.json();
  const tracks = [
    ...(queueData.openRequests || []).map((t) => ({ title: t.title, artist: t.artist, album: t.album || "", durationMs: Number(t.duration_ms) || 0 })),
    ...(queueData.radar || []).map((t) => ({ title: t.title, artist: t.artist, album: t.album || "", durationMs: Number(t.durationMs) || 0 }))
  ].slice(0, BATCH_LIMIT);

  console.log(`Found ${tracks.length} tracks to process.`);

  let okCount = 0;
  for (const tr of tracks) {
    const label = [tr.artist, tr.title].filter(Boolean).join(" — ");
    try {
      let lrcContent = "";
      let sourceLabel = "";
      let plainRef = "";

      // 1. LRCLIB synced fast-path
      const lrc = await findLrclib(tr.title, tr.artist);
      if (lrc?.syncedLyrics && LRC_RE.test(lrc.syncedLyrics)) {
        lrcContent = lrc.syncedLyrics;
        sourceLabel = "LRCLIB";
        const cleaned = await refineGemini(
          `Clean spelling, ZWNJ, and line breaks for "${label}". Keep ALL [mm:ss.xx] timestamps intact. Output ONLY LRC:\n\n${lrcContent}`
        );
        if (cleaned) {
          lrcContent = cleaned.text;
          sourceLabel += ` -> ${cleaned.model}`;
        }
      } else {
        if (lrc?.plainLyrics) plainRef = lrc.plainLyrics;

        // 2. RadioJavan + JioSaavn full audio
        const query = [tr.artist, tr.title].filter(Boolean).join(" ").trim();
        const [rj, saavn] = await Promise.all([searchRadioJavan(query), searchJioSaavn(query)]);
        const candidates = [...rj, ...saavn]
          .map((c) => ({ c, s: scoreMatch(c, tr.title, tr.artist) }))
          .filter((x) => x.s >= 0.35)
          .sort((a, b) => b.s - a.s)
          .slice(0, 3);

        let audio = null;
        for (const { c } of candidates) {
          const url = c.source === "RadioJavan" ? await resolveRadioJavanUrl(c) : c.audioUrl;
          if (!url) continue;
          audio = await downloadAudioBuffer(url, c.source);
          if (audio) {
            sourceLabel = c.source;
            break;
          }
        }

        // 3. yt-dlp fallback
        if (!audio && ytDlpAvailable) {
          audio = await downloadWithYtDlp(query);
          if (audio) sourceLabel = "yt-dlp";
        }

        if (audio && GROQ_API_KEY) {
          const rawLrc = await transcribeGroq(audio);
          lrcContent = rawLrc;
          const prompt = plainRef
            ? `Align EXISTING LYRICS to WHISPER TIMESTAMPS for "${label}". Output ONLY LRC:\n\nWHISPER:\n${rawLrc}\n\nLYRICS:\n${plainRef}`
            : `Fix transcription mistakes, Persian ZWNJ, and line breaks for "${label}". Keep [mm:ss.xx] timestamps intact. Output ONLY LRC:\n\n${rawLrc}`;
          const cleaned = await refineGemini(prompt);
          if (cleaned) {
            lrcContent = cleaned.text;
            sourceLabel += ` + ${GROQ_MODEL} -> ${cleaned.model}`;
          } else {
            sourceLabel += ` + ${GROQ_MODEL}`;
          }
        } else if (plainRef) {
          lrcContent = plainRef;
          sourceLabel = "LRCLIB (plain)";
        }
      }

      if (!lrcContent || lrcContent.length < 16) {
        console.log(`SKIP  ${label} (not found)`);
        continue;
      }

      const subRes = await fetch(`${WORKER_URL}/admin/api/lyrics/pipeline/submit`, {
        method: "POST",
        headers: {
          authorization: `Bearer ${ADMIN_TOKEN}`,
          "content-type": "application/json"
        },
        body: JSON.stringify({
          title: tr.title,
          artist: tr.artist,
          album: tr.album,
          durationMs: tr.durationMs,
          lrcContent
        })
      });
      if (!subRes.ok) {
        console.log(`ERR   ${label} (submit HTTP ${subRes.status})`);
        continue;
      }
      okCount++;
      console.log(`OK    ${label} [${sourceLabel}]`);
    } catch (err) {
      console.log(`ERR   ${label}: ${err?.message || err}`);
    }
  }
  console.log(`Done. Submitted ${okCount}/${tracks.length} tracks to approval queue.`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
