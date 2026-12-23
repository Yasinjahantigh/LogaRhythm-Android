import http from "node:http";
import worker from "../worker.js";
import { createFakeD1, createFakeKV } from "../test/fake-d1.js";

const PORT = Number(process.env.PORT || 8787);
const DB = createFakeD1();
const INSTALLS = createFakeKV();

const ADMIN_TOKEN = "dev-token";
const env = {
  DB,
  INSTALLS,
  ADMIN_TOKEN,
  TELEGRAM_BOT_TOKEN: "dev-bot",
  TELEGRAM_CHAT_ID: "dev-chat"
};

globalThis.fetch = async (url, init) => {
  if (String(url).startsWith("https://api.telegram.org/")) {
    const body = JSON.parse(init?.body || "{}");
    console.log("\n--- STUB TELEGRAM ---\n" + (body.text || "") + "\n---------------------\n");
    return new Response(JSON.stringify({ ok: true }), { status: 200 });
  }
  throw new Error(`Unexpected external fetch in dev-admin: ${url}`);
};

async function seed() {
  for (let i = 1; i <= 18; i++) {
    await worker.fetch(new Request("http://localhost/hit", {
      method: "POST", headers: { "content-type": "application/json" },
      body: JSON.stringify({
        installId: `00000000-0000-0000-0000-${String(i).padStart(12, "0")}`,
        version: i % 3 === 0 ? "3.8.5" : "3.8.4",
        code: i % 3 === 0 ? 30805 : 30804,
        channel: i % 4 === 0 ? "desktop" : "github"
      })
    }), env);
  }
  await worker.fetch(new Request("http://localhost/crash", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({
      installId: "00000000-0000-0000-0000-000000000001",
      version: "3.8.5", code: 30805, exceptionType: "IllegalStateException",
      message: "ExoPlayer surface released while rendering",
      stackTrace: "at com.yasinjahantigh.logarhythm.playback.PlayerEngine.bindSurface(PlayerEngine.kt:142)\n"
    })
  }), env);
  await worker.fetch(new Request("http://localhost/report", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({
      version: "3.8.5", category: "ui", device: "Pixel 8", androidVersion: "15",
      description: "Vinyl scrub lags slightly when seeking fast on long FLAC files."
    })
  }), env);
  await worker.fetch(new Request("http://localhost/lyrics/contribute", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({
      title: "Bahar Delneshin", artist: "Banan",
      lrcContent: "[00:12.00]Bia ke baz konam dar\n[00:18.50]Be roy e bahar e delneshin\n[00:25.00]Gole omid shekofteh"
    })
  }), env);
  await worker.fetch(new Request("http://localhost/lyrics/request", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ title: "Nava", artist: "Mohammadreza Shajarian" })
  }), env);
  await worker.fetch(new Request("http://localhost/listening-weekly", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({
      week: "2026-W50",
      installId: "00000000-0000-0000-0000-000000000001",
      totalPlays: 42,
      totalMinutes: 168,
      topTracks: [
        { title: "Bahar Delneshin", artist: "Banan", plays: 12 },
        { title: "Nava", artist: "Mohammadreza Shajarian", plays: 9 }
      ]
    })
  }), env);
}

await seed();

const server = http.createServer(async (req, res) => {
  const chunks = [];
  for await (const c of req) chunks.push(c);
  const body = chunks.length ? Buffer.concat(chunks) : undefined;
  const url = `http://localhost:${PORT}${req.url}`;
  const headers = new Headers();
  for (const [k, v] of Object.entries(req.headers)) {
    if (v != null) headers.set(k, Array.isArray(v) ? v.join(", ") : v);
  }
  const request = new Request(url, {
    method: req.method,
    headers,
    body: req.method === "GET" || req.method === "HEAD" ? undefined : body
  });
  const response = await worker.fetch(request, env);
  const outHeaders = {};
  response.headers.forEach((v, k) => {
    // Allow cookie over plain http://localhost for local preview
    if (k.toLowerCase() === "set-cookie") {
      outHeaders[k] = v.replace(/;\s*Secure/gi, "");
    } else {
      outHeaders[k] = v;
    }
  });
  res.writeHead(response.status, outHeaders);
  res.end(Buffer.from(await response.arrayBuffer()));
});

server.listen(PORT, () => {
  console.log(`LogaRhythm Admin Dev Server: http://localhost:${PORT}/admin  (ADMIN_TOKEN="${ADMIN_TOKEN}")`);
});
