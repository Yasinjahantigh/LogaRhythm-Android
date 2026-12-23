export const MAX_BODY_SMALL = 4096;
export const MAX_BODY_REPORT = 24576;
export const MAX_BODY_LYRICS = 40960;
export const MAX_LYRICS_CHARS = 32000;
export const MAX_FIELD = 64;
export const DAY_MS = 24 * 60 * 60 * 1000;
export const TTL_30_DAYS = 30 * 24 * 60 * 60;
export const TTL_90_DAYS = 90 * 24 * 60 * 60;

export const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, POST, PATCH, DELETE, OPTIONS",
  "access-control-allow-headers": "content-type, authorization, x-admin-token"
};

export function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS, "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }
  });
}

export function adminJson(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-robots-tag": "noindex, nofollow",
      "x-content-type-options": "nosniff",
      "referrer-policy": "no-referrer",
      ...extraHeaders
    }
  });
}

export async function parseBody(request, maxBytes) {
  const text = await request.text();
  if (text.length > maxBytes) {
    return { error: json({ error: "too large" }, 413) };
  }
  try {
    return { data: JSON.parse(text) };
  } catch {
    return { error: json({ error: "bad json" }, 400) };
  }
}

export async function parseAdminBody(request, maxBytes) {
  const text = await request.text();
  if (text.length > maxBytes) {
    return { error: adminJson({ error: "too large" }, 413) };
  }
  if (!text.trim()) return { data: {} };
  try {
    return { data: JSON.parse(text) };
  } catch {
    return { error: adminJson({ error: "bad json" }, 400) };
  }
}

export function field(value, max = MAX_FIELD) {
  return typeof value === "string"
    ? value.replace(/[\r\n\t]/g, " ").trim().slice(0, max)
    : "";
}

export function sanitizeMultiline(value, max) {
  return typeof value === "string"
    ? value.replace(/\r\n/g, "\n").trim().slice(0, max)
    : "";
}

export function randomHex(bytesLen) {
  const bytes = new Uint8Array(bytesLen);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function randomDigits(length = 6) {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < length; i++) {
    out += String(bytes[i] % 10);
  }
  return out;
}

export async function sha256Hex(input) {
  const bytes = new TextEncoder().encode(String(input || ""));
  const buf = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(buf))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export function timingSafeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) diff |= ab[i] ^ bb[i];
  return diff === 0;
}

export function extractBearer(request) {
  const auth = request.headers.get("authorization") || "";
  if (auth.toLowerCase().startsWith("bearer ")) return auth.slice(7).trim();
  return "";
}

export function clientIp(request) {
  return request.headers.get("cf-connecting-ip") || request.headers.get("x-forwarded-for")?.split(",")[0]?.trim() || "unknown";
}

export async function checkRateLimitD1(db, bucket, limit, windowMs, now = Date.now()) {
  const row = await db.prepare(
    `SELECT count, expires_ms FROM admin_rate WHERE bucket = ?1 LIMIT 1`
  ).bind(bucket).first();
  if (!row || Number(row.expires_ms) <= now) {
    await db.prepare(
      `INSERT INTO admin_rate (bucket, count, expires_ms) VALUES (?1, 1, ?2)
       ON CONFLICT(bucket) DO UPDATE SET count = 1, expires_ms = excluded.expires_ms`
    ).bind(bucket, now + windowMs).run();
    return { allowed: true, count: 1, remaining: Math.max(0, limit - 1) };
  }
  const current = Number(row.count) || 0;
  if (current >= limit) {
    return { allowed: false, count: current, remaining: 0, retryAfterSec: Math.max(1, Math.ceil((Number(row.expires_ms) - now) / 1000)) };
  }
  await db.prepare(
    `UPDATE admin_rate SET count = count + 1 WHERE bucket = ?1`
  ).bind(bucket).run();
  return { allowed: true, count: current + 1, remaining: Math.max(0, limit - current - 1) };
}
