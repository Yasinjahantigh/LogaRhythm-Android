import test from "node:test";
import assert from "node:assert/strict";
import worker from "./worker.js";
import { toJalali, toGregorian } from "./src/lib/jalali.js";
import { createFakeD1, createFakeKV } from "./test/fake-d1.js";

function setupEnv() {
  const DB = createFakeD1();
  const INSTALLS = createFakeKV();
  const telegramMessages = [];
  const origFetch = globalThis.fetch;
  globalThis.fetch = async (url, init) => {
    const u = String(url);
    if (u.startsWith("https://api.telegram.org/")) {
      const body = JSON.parse(init?.body || "{}");
      telegramMessages.push(body.text || "");
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    }
    return origFetch(url, init);
  };
  return {
    env: {
      DB,
      INSTALLS,
      ADMIN_TOKEN: "super-secret-admin-token",
      TELEGRAM_BOT_TOKEN: "fake-bot-token",
      TELEGRAM_CHAT_ID: "123456"
    },
    telegramMessages,
    cleanup() {
      globalThis.fetch = origFetch;
    }
  };
}

async function loginAsAdmin(env, telegramMessages) {
  const startRes = await worker.fetch(new Request("https://worker.test/admin/api/login/start", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "1.2.3.4" },
    body: JSON.stringify({ token: env.ADMIN_TOKEN })
  }), env);
  assert.equal(startRes.status, 200);
  const startBody = await startRes.json();
  const lastMsg = telegramMessages[telegramMessages.length - 1] || "";
  const match = /Login Code:\s*(\d{6})/.exec(lastMsg);
  assert.ok(match, `Expected 6-digit code in telegram message: ${lastMsg}`);
  const verifyRes = await worker.fetch(new Request("https://worker.test/admin/api/login/verify", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "1.2.3.4" },
    body: JSON.stringify({ challengeId: startBody.challengeId, code: match[1], remember: true })
  }), env);
  assert.equal(verifyRes.status, 200);
  const setCookie = verifyRes.headers.get("set-cookie") || "";
  const cookie = setCookie.split(";")[0];
  const verifyBody = await verifyRes.json();
  return { cookie, csrf: verifyBody.csrf };
}

test("jalali conversions match known reference dates", () => {
  assert.deepEqual(toJalali(2026, 3, 21), { jy: 1405, jm: 1, jd: 1 });
  assert.deepEqual(toJalali(2025, 3, 21), { jy: 1404, jm: 1, jd: 1 });
  assert.deepEqual(toJalali(2026, 12, 19), { jy: 1405, jm: 9, jd: 28 });
  assert.deepEqual(toJalali(2027, 3, 21), { jy: 1406, jm: 1, jd: 1 });
  assert.deepEqual(toGregorian(1405, 1, 1), { gy: 2026, gm: 3, gd: 21 });
});

test("crash grouping merges identical crashes across line numbers and suppresses Telegram spam", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    const c1 = await worker.fetch(new Request("https://worker.test/crash", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        installId: "11111111-1111-1111-1111-111111111111",
        version: "3.8.0", code: 30800, exceptionType: "NullPointerException",
        message: "boom",
        stackTrace: "at com.yasinjahantigh.logarhythm.Player.play(Player.kt:42)"
      })
    }), env);
    const c2 = await worker.fetch(new Request("https://worker.test/crash", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        installId: "22222222-2222-2222-2222-222222222222",
        version: "3.8.1", code: 30801, exceptionType: "NullPointerException",
        message: "boom again",
        stackTrace: "at com.yasinjahantigh.logarhythm.Player.play(Player.kt:99)"
      })
    }), env);
    assert.equal(c1.status, 200);
    assert.equal(c2.status, 200);
    const b1 = await c1.json();
    const b2 = await c2.json();
    assert.equal(b1.id, b2.id);
    assert.equal(telegramMessages.length, 0, "No Telegram spam per crash by default");

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const listRes = await worker.fetch(new Request("https://worker.test/admin/api/crashes", {
      headers: { cookie }
    }), env);
    assert.equal(listRes.headers.get("access-control-allow-origin"), null);
    const listBody = await listRes.json();
    assert.equal(listBody.items.length, 1);
    assert.equal(listBody.items[0].count, 2);
    assert.equal(listBody.items[0].install_count, 2);

    // Mark fixed at code 30801, then crash on 30900 -> regressed + Telegram alert
    const patchRes = await worker.fetch(new Request(`https://worker.test/admin/api/crashes/${b1.id}`, {
      method: "PATCH",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ status: "fixed", fixedAtCode: 30801 })
    }), env);
    assert.equal(patchRes.status, 200);

    const tgBefore = telegramMessages.length;
    await worker.fetch(new Request("https://worker.test/crash", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        installId: "33333333-3333-3333-3333-333333333333",
        version: "3.9.0", code: 30900, exceptionType: "NullPointerException",
        message: "regressed",
        stackTrace: "at com.yasinjahantigh.logarhythm.Player.play(Player.kt:120)"
      })
    }), env);
    assert.equal(telegramMessages.length, tgBefore + 1);
    const g = await env.DB.prepare("SELECT status FROM crash_groups WHERE fingerprint = ?1").bind(b1.id).first();
    assert.equal(g.status, "regressed");

    // Bulk delete fixed (mark fixed first)
    await worker.fetch(new Request(`https://worker.test/admin/api/crashes/${b1.id}`, {
      method: "PATCH",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ status: "fixed" })
    }), env);
    const delRes = await worker.fetch(new Request("https://worker.test/admin/api/crashes/bulk-delete", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ scope: "fixed" })
    }), env);
    assert.equal((await delRes.json()).deleted, 1);
  } finally {
    cleanup();
  }
});

test("report triggers Telegram alert immediately", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    const res = await worker.fetch(new Request("https://worker.test/report", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ version: "3.8.5", category: "audio", description: "Audio stutter on bluetooth" })
    }), env);
    assert.equal(res.status, 200);
    assert.equal(telegramMessages.length, 1);
    assert.match(telegramMessages[0], /Audio stutter/);
  } finally {
    cleanup();
  }
});

test("lyrics go to pending queue, approve publishes and clears KV cache, request dedupes votes", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    // Seed stale KV cache entry
    await env.INSTALLS.put("cs_lyrics:shajarian::morgh e sahar", JSON.stringify({
      title: "Morgh e Sahar", artist: "Shajarian", lrcContent: "[00:01.00]stale copy line here"
    }));

    const subRes = await worker.fetch(new Request("https://worker.test/lyrics/contribute", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        title: "Morgh e Sahar",
        artist: "Shajarian",
        lrcContent: "[00:05.00]Morgh e sahar naleh sar kon\n[00:12.00]Dagh e mara tazeh tar kon"
      })
    }), env);
    assert.equal(subRes.status, 200);
    const subBody = await subRes.json();
    assert.equal(subBody.status, "pending");

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const appRes = await worker.fetch(new Request(`https://worker.test/admin/api/lyrics/submissions/${subBody.submissionId}/approve`, {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ locked: true })
    }), env);
    assert.equal(appRes.status, 200);
    // Stale KV copy must be removed
    assert.equal(await env.INSTALLS.get("cs_lyrics:shajarian::morgh e sahar"), null);

    const lookupRes = await worker.fetch(new Request("https://worker.test/lyrics/lookup?title=Morgh+e+Sahar&artist=Shajarian"), env);
    const lookupBody = await lookupRes.json();
    assert.equal(lookupBody.found, true);
    assert.match(lookupBody.lrcContent, /Morgh e sahar/);

    // Request lyrics vote dedupe
    const r1 = await worker.fetch(new Request("https://worker.test/lyrics/request", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.1" },
      body: JSON.stringify({ title: "New Song", artist: "Artist X" })
    }), env);
    const r2 = await worker.fetch(new Request("https://worker.test/lyrics/request", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.1" },
      body: JSON.stringify({ title: "New Song", artist: "Artist X" })
    }), env);
    const r3 = await worker.fetch(new Request("https://worker.test/lyrics/request", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.2" },
      body: JSON.stringify({ title: "New Song", artist: "Artist X" })
    }), env);
    assert.equal((await r1.json()).requestCount, 1);
    assert.equal((await r2.json()).requestCount, 1);
    assert.equal((await r3.json()).requestCount, 2);
  } finally {
    cleanup();
  }
});

test("lyrics auto-approve only runs when enabled, synced, no live row, and submit_count >= 2", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    await worker.fetch(new Request("https://worker.test/admin/api/settings", {
      method: "PUT",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ lyrics_auto_approve: true })
    }), env);

    const payload = {
      title: "Auto Track", artist: "Auto Artist",
      lrcContent: "[00:10.00]First synced lyric line\n[00:20.00]Second synced lyric line"
    };
    const first = await (await worker.fetch(new Request("https://worker.test/lyrics/contribute", {
      method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(payload)
    }), env)).json();
    assert.equal(first.status, "pending");

    const second = await (await worker.fetch(new Request("https://worker.test/lyrics/contribute", {
      method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(payload)
    }), env)).json();
    assert.equal(second.status, "approved");
    assert.equal(second.autoApproved, true);
  } finally {
    cleanup();
  }
});

test("auth enforces rate limit, csrf, machine bearer whitelist, and redacted export", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    // 5 wrong tokens -> 401, 6th -> 429
    for (let i = 0; i < 5; i++) {
      const r = await worker.fetch(new Request("https://worker.test/admin/api/login/start", {
        method: "POST",
        headers: { "content-type": "application/json", "cf-connecting-ip": "5.5.5.5" },
        body: JSON.stringify({ token: "wrong" })
      }), env);
      assert.equal(r.status, 401);
    }
    const locked = await worker.fetch(new Request("https://worker.test/admin/api/login/start", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "5.5.5.5" },
      body: JSON.stringify({ token: "wrong" })
    }), env);
    assert.equal(locked.status, 429);

    // Bearer works on reco/export, NOT on /admin/api/crashes
    const recoRes = await worker.fetch(new Request("https://worker.test/admin/reco/export?limit=5", {
      headers: { authorization: `Bearer ${env.ADMIN_TOKEN}` }
    }), env);
    assert.equal(recoRes.status, 200);
    const crashesBearer = await worker.fetch(new Request("https://worker.test/admin/api/crashes", {
      headers: { authorization: `Bearer ${env.ADMIN_TOKEN}` }
    }), env);
    assert.equal(crashesBearer.status, 401);

    // Missing CSRF -> 403
    const { cookie } = await loginAsAdmin(env, telegramMessages);
    const noCsrf = await worker.fetch(new Request("https://worker.test/admin/api/settings", {
      method: "PUT",
      headers: { cookie, "content-type": "application/json" },
      body: JSON.stringify({ daily_digest: false })
    }), env);
    assert.equal(noCsrf.status, 403);

    // Create account and confirm recovery_hash is redacted in export
    await worker.fetch(new Request("https://worker.test/account/create", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ deviceId: "dev-123", deviceName: "Test Phone" })
    }), env);
    const expRes = await worker.fetch(new Request("https://worker.test/admin/api/export?table=accounts&format=ndjson", {
      headers: { authorization: `Bearer ${env.ADMIN_TOKEN}` }
    }), env);
    assert.equal(expRes.status, 200);
    const expText = await expRes.text();
    assert.ok(!expText.includes("recovery_hash"));
  } finally {
    cleanup();
  }
});

test("community wrapped hides percentiles below 20 listeners and weekly data survives cron", async () => {
  const { env, cleanup } = setupEnv();
  try {
    await worker.fetch(new Request("https://worker.test/listening-weekly", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        week: "2026-W50",
        installId: "11111111-2222-3333-4444-555555555555",
        totalPlays: 14,
        totalMinutes: 55,
        topTracks: [{ title: "Test Song", artist: "Test Artist", plays: 6 }]
      })
    }), env);

    await worker.scheduled({}, env, null);

    const wRes = await worker.fetch(new Request("https://worker.test/wrapped/community?calendar=jalali&year=1405"), env);
    assert.equal(wRes.status, 200);
    const w = await wRes.json();
    assert.equal(w.listeners, 1);
    assert.equal(w.totalMinutes, 55);
    assert.equal(w.percentiles, null);
    assert.equal(w.topTracks[0].title, "Test Song");
  } finally {
    cleanup();
  }
});

test("broadcasts, polls, two-way replies, and anonymous user timeline work end-to-end", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    const userA = "aaaaaaaa-1111-2222-3333-444444444444";
    const userB = "bbbbbbbb-1111-2222-3333-444444444444";

    // User A sends weekly listening report + bug report
    const wkRes = await worker.fetch(new Request("https://worker.test/listening-weekly", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        week: "2026-W51",
        installId: userA,
        totalPlays: 22,
        totalMinutes: 94,
        topTracks: [{ title: "Gole Yakh", artist: "Kourosh", plays: 9 }]
      })
    }), env);
    assert.equal(wkRes.status, 200);

    const repRes = await worker.fetch(new Request("https://worker.test/report", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        installId: userA,
        version: "2.8.6",
        code: 20806,
        category: "audio",
        description: "Crackling on bluetooth"
      })
    }), env);
    assert.equal(repRes.status, 200);
    const repBody = await repRes.json();
    const reportId = Number(String(repBody.id).split(":")[1]);

    // Admin logs in & creates broadcast with poll
    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const bcRes = await worker.fetch(new Request("https://worker.test/admin/api/broadcasts", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        title: "Nowruz Update",
        body: "Which feature next?",
        kind: "poll",
        targetPlatform: "android",
        pollOptions: ["Lyrics Editor", "Desktop Sync"],
        allowReply: true,
        pinned: true
      })
    }), env);
    assert.equal(bcRes.status, 200);
    const { id: broadcastId } = await bcRes.json();

    // User A fetches inbox & votes & replies to broadcast
    const inbox1Res = await worker.fetch(new Request(`https://worker.test/inbox?installId=${userA}&platform=android&code=20806`), env);
    assert.equal(inbox1Res.status, 200);
    const inbox1 = await inbox1Res.json();
    assert.ok(inbox1.anonHandle.startsWith("#"));
    assert.equal(inbox1.broadcasts.length, 1);
    assert.equal(inbox1.threads.length, 1);

    // Desktop user should NOT see android-only broadcast
    const deskRes = await worker.fetch(new Request(`https://worker.test/inbox?installId=${userB}&platform=desktop&code=20806`), env);
    const deskInbox = await deskRes.json();
    assert.equal(deskInbox.broadcasts.length, 0);

    const voteRes = await worker.fetch(new Request("https://worker.test/inbox/vote", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ installId: userA, broadcastId, optionIdx: 0 })
    }), env);
    assert.equal(voteRes.status, 200);
    const voteBody = await voteRes.json();
    assert.deepEqual(voteBody.pollCounts, [1, 0]);

    const tgBefore = telegramMessages.length;
    const replyRes = await worker.fetch(new Request("https://worker.test/inbox/reply", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ installId: userA, threadType: "broadcast", threadId: String(broadcastId), body: "Lyrics editor please!" })
    }), env);
    assert.equal(replyRes.status, 200);
    assert.equal(telegramMessages.length, tgBefore + 1, "User reply should notify Telegram");

    // User B cannot reply to User A's bug report
    const hijackRes = await worker.fetch(new Request("https://worker.test/inbox/reply", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ installId: userB, threadType: "report", threadId: String(reportId), body: "Not mine" })
    }), env);
    assert.equal(hijackRes.status, 404);

    // Admin sees overview unread count = 1, lists anonymous users, opens timeline, and replies to report
    const ovRes = await worker.fetch(new Request("https://worker.test/admin/api/overview", { headers: { cookie } }), env);
    const ov = await ovRes.json();
    assert.equal(ov.counts.unreadReplies, 1);
    assert.equal(ov.counts.activeBroadcasts, 1);

    const usersRes = await worker.fetch(new Request("https://worker.test/admin/api/users", { headers: { cookie } }), env);
    const users = await usersRes.json();
    assert.equal(users.items.length, 1);
    const userHash = users.items[0].installHash;
    assert.equal(users.items[0].totalMinutes, 94);
    assert.equal(users.items[0].reportsCount, 1);
    assert.equal(users.items[0].unreadReplies, 1);

    const tlRes = await worker.fetch(new Request(`https://worker.test/admin/api/users/${userHash}`, { headers: { cookie } }), env);
    const tl = await tlRes.json();
    assert.equal(tl.weeklySubmissions.length, 1);
    assert.equal(tl.weeklySubmissions[0].topTracks[0].title, "Gole Yakh");
    assert.equal(tl.reports.length, 1);
    assert.equal(tl.votes.length, 1);

    // Admin replies to report & marks fixed
    const admReplyRes = await worker.fetch(new Request("https://worker.test/admin/api/messages/reply", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        threadType: "report",
        threadId: String(reportId),
        installHash: userHash,
        body: "Fixed in v2.8.7!",
        markStatus: "fixed"
      })
    }), env);
    assert.equal(admReplyRes.status, 200);

    // User A sees unread admin reply and marks read
    const inbox2Res = await worker.fetch(new Request(`https://worker.test/inbox?installId=${userA}&platform=android&code=20806`), env);
    const inbox2 = await inbox2Res.json();
    assert.equal(inbox2.unreadCount, 1);
    assert.equal(inbox2.threads[0].status, "fixed");
    assert.equal(inbox2.threads[0].messages[0].body, "Fixed in v2.8.7!");

    const readRes = await worker.fetch(new Request("https://worker.test/inbox/read", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ installId: userA, threadType: "all" })
    }), env);
    assert.equal(readRes.status, 200);

    const inbox3Res = await worker.fetch(new Request(`https://worker.test/inbox?installId=${userA}&platform=android&code=20806`), env);
    const inbox3 = await inbox3Res.json();
    assert.equal(inbox3.unreadCount, 0);

    // Per-user weekly breakdown in listening endpoint
    const lstRes = await worker.fetch(new Request("https://worker.test/admin/api/listening?calendar=jalali", { headers: { cookie } }), env);
    const lst = await lstRes.json();
    assert.equal(lst.userWeeks.length, 1);
    assert.equal(lst.userWeeks[0].anonHandle, inbox1.anonHandle);
    assert.equal(lst.userWeeks[0].topTracks[0].title, "Gole Yakh");
  } finally {
    cleanup();
  }
});

test("spotify-style accounts, quick login, manual admin reset, tombstones, and delete work end-to-end", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  try {
    const installId = "cccccccc-1111-2222-3333-444444444444";

    // Register with @username + password + displayName
    const regRes = await worker.fetch(new Request("https://worker.test/account/register", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.1" },
      body: JSON.stringify({
        username: "Yasin.Test",
        password: "initialPassword1",
        displayName: "Yasin",
        avatarColor: "#d6b36e",
        email: "yasin@example.com",
        deviceId: "dev-phone-1",
        deviceName: "Pixel",
        platform: "android"
      })
    }), env);
    assert.equal(regRes.status, 200);
    const reg = await regRes.json();
    assert.equal(reg.username, "yasin.test");
    assert.equal(reg.hasPassword, true);
    assert.ok(reg.recoveryCode.startsWith("LG-"));
    assert.ok(reg.authToken);

    // Duplicate username rejected with 409
    const dupRes = await worker.fetch(new Request("https://worker.test/account/register", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.2" },
      body: JSON.stringify({
        username: "yasin.test",
        password: "anotherPassword",
        deviceId: "dev-2"
      })
    }), env);
    assert.equal(dupRes.status, 409);

    // Wrong password rejected with 401
    const badLogin = await worker.fetch(new Request("https://worker.test/account/login", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.3" },
      body: JSON.stringify({ identifier: "yasin.test", password: "wrong", deviceId: "dev-pc-1" })
    }), env);
    assert.equal(badLogin.status, 401);

    // Quick login start + claim on Desktop
    const qlStart = await worker.fetch(new Request("https://worker.test/account/quick-login/start", {
      method: "POST",
      headers: { authorization: `Bearer ${reg.authToken}` }
    }), env);
    assert.equal(qlStart.status, 200);
    const { code: qlCode } = await qlStart.json();
    assert.match(qlCode, /^\d{6}$/);

    const qlClaim = await worker.fetch(new Request("https://worker.test/account/quick-login/claim", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.4" },
      body: JSON.stringify({ code: qlCode, deviceId: "dev-pc-1", deviceName: "Windows PC", platform: "desktop" })
    }), env);
    assert.equal(qlClaim.status, 200);
    const pcSession = await qlClaim.json();
    assert.equal(pcSession.accountId, reg.accountId);

    // Profile update + /me shows 2 devices
    const profRes = await worker.fetch(new Request("https://worker.test/account/profile", {
      method: "PATCH",
      headers: { authorization: `Bearer ${reg.authToken}`, "content-type": "application/json" },
      body: JSON.stringify({ bio: "Late night listener", avatarColor: "#8FA8C6" })
    }), env);
    assert.equal(profRes.status, 200);
    const meRes = await worker.fetch(new Request("https://worker.test/account/me", {
      headers: { authorization: `Bearer ${reg.authToken}` }
    }), env);
    const me = await meRes.json();
    assert.equal(me.devices.length, 2);
    assert.equal(me.account.bio, "Late night listener");

    // Sync: add favorite + playlist, then unfavorite + delete playlist -> tombstones returned
    const s1 = await worker.fetch(new Request("https://worker.test/account/sync", {
      method: "POST",
      headers: { authorization: `Bearer ${reg.authToken}`, "content-type": "application/json" },
      body: JSON.stringify({
        deviceId: "dev-phone-1",
        sinceMs: 0,
        playlists: [{ name: "Chill", tracks: [{ title: "Song A", artist: "Artist A", durationMs: 200000 }] }],
        favorites: [{ title: "Song A", artist: "Artist A", durationMs: 200000, isFavorite: true }]
      })
    }), env);
    assert.equal(s1.status, 200);
    const s1Body = await s1.json();
    assert.equal(s1Body.summary.playlistsCount, 1);
    assert.equal(s1Body.summary.favoritesCount, 1);

    const s2 = await worker.fetch(new Request("https://worker.test/account/sync", {
      method: "POST",
      headers: { authorization: `Bearer ${reg.authToken}`, "content-type": "application/json" },
      body: JSON.stringify({
        deviceId: "dev-phone-1",
        sinceMs: 0,
        deletedPlaylists: ["Chill"],
        favorites: [{ title: "Song A", artist: "Artist A", durationMs: 200000, isFavorite: false }]
      })
    }), env);
    const s2Body = await s2.json();
    assert.ok(s2Body.deletedPlaylists.includes("chill"));
    assert.equal(s2Body.deletedFavorites.length, 1);
    assert.equal(s2Body.summary.playlistsCount, 0);
    assert.equal(s2Body.summary.favoritesCount, 0);

    // Revoke PC device + verify its token is dead
    const pcDev = me.devices.find((d) => !d.current);
    const revRes = await worker.fetch(new Request(`https://worker.test/account/devices/${pcDev.id}`, {
      method: "DELETE",
      headers: { authorization: `Bearer ${reg.authToken}` }
    }), env);
    assert.equal(revRes.status, 200);
    const pcMeAfter = await worker.fetch(new Request("https://worker.test/account/me", {
      headers: { authorization: `Bearer ${pcSession.authToken}` }
    }), env);
    assert.equal(pcMeAfter.status, 401);

    // Manual admin password reset flow (with Telegram alert + DM in app inbox!)
    const tgBefore = telegramMessages.length;
    const reqResetRes = await worker.fetch(new Request("https://worker.test/account/reset-request", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.5" },
      body: JSON.stringify({ identifier: "@yasin.test", contact: "@yasintg", note: "Forgot password", installId })
    }), env);
    assert.equal(reqResetRes.status, 200);
    const { requestId } = await reqResetRes.json();
    assert.equal(telegramMessages.length, tgBefore + 1);

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const ovRes = await worker.fetch(new Request("https://worker.test/admin/api/overview", { headers: { cookie } }), env);
    const ov = await ovRes.json();
    assert.equal(ov.counts.pendingResets, 1);

    const approveRes = await worker.fetch(new Request(`https://worker.test/admin/api/accounts/reset-requests/${requestId}/approve`, {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ sendToInbox: true })
    }), env);
    assert.equal(approveRes.status, 200);
    const { resetCode, sentToInbox } = await approveRes.json();
    assert.ok(resetCode.startsWith("RST-"));
    assert.equal(sentToInbox, true);

    // User receives reset code inside app inbox!
    const inboxRes = await worker.fetch(new Request(`https://worker.test/inbox?installId=${installId}&platform=android`), env);
    const inbox = await inboxRes.json();
    assert.ok(inbox.directMessages.some((m) => m.body.includes(resetCode)));

    // Complete password reset and login with new password
    const doneRes = await worker.fetch(new Request("https://worker.test/account/reset-complete", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.6" },
      body: JSON.stringify({
        identifier: "yasin.test",
        resetCode,
        newPassword: "brandNewPassword9",
        deviceId: "dev-phone-2"
      })
    }), env);
    assert.equal(doneRes.status, 200);

    const newLoginRes = await worker.fetch(new Request("https://worker.test/account/login", {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "9.9.9.7" },
      body: JSON.stringify({ identifier: "yasin.test", password: "brandNewPassword9", deviceId: "dev-phone-3" })
    }), env);
    assert.equal(newLoginRes.status, 200);
    const newSession = await newLoginRes.json();

    // Backup export redacts password_hash and recovery_hash
    const expRes = await worker.fetch(new Request("https://worker.test/admin/api/export?table=accounts&format=ndjson", {
      headers: { authorization: `Bearer ${env.ADMIN_TOKEN}` }
    }), env);
    const expText = await expRes.text();
    assert.ok(!expText.includes("password_hash"));
    assert.ok(!expText.includes("recovery_hash"));

    // Delete account permanently
    const delRes = await worker.fetch(new Request("https://worker.test/account", {
      method: "DELETE",
      headers: { authorization: `Bearer ${newSession.authToken}`, "content-type": "application/json" },
      body: JSON.stringify({ password: "brandNewPassword9", confirmText: "DELETE" })
    }), env);
    assert.equal(delRes.status, 200);
    const afterDel = await worker.fetch(new Request("https://worker.test/account/me", {
      headers: { authorization: `Bearer ${newSession.authToken}` }
    }), env);
    assert.equal(afterDel.status, 401);
  } finally {
    cleanup();
  }
});

test("AI lyrics studio masks keys, falls back across ordered Gemini models on 429, and converts Whisper segments to LRC", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  const prevFetch = globalThis.fetch;
  try {
    const geminiCalls = [];
    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.startsWith("https://generativelanguage.googleapis.com/")) {
        geminiCalls.push(u);
        if (u.includes("gemini-2.5-flash:")) {
          return new Response(JSON.stringify({ error: { message: "quota exceeded" } }), { status: 429 });
        }
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: "[00:01.50] برآمد بادِ صبح و بویِ نوروز" }] } }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u === "https://api.groq.com/openai/v1/audio/transcriptions") {
        return new Response(JSON.stringify({
          text: "برآمد باد صبح",
          segments: [{ start: 1.5, text: "برآمد باد صبح" }, { start: 5.25, text: "به کام دوستان" }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      return prevFetch(url, init);
    };

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);

    const saveRes = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/config", {
      method: "PUT",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        groqApiKey: "gsk_test_secret_123456",
        groqModel: "whisper-large-v3-turbo",
        geminiApiKeys: "AIzaKeyOne123456\n",
        geminiModels: "gemini-2.5-flash\ngemini-2.0-flash",
        replaceGeminiKeys: true
      })
    }), env);
    assert.equal(saveRes.status, 200);
    const saved = await saveRes.json();
    assert.equal(saved.config.hasGroqKey, true);
    assert.ok(!saved.config.groqKeyPreview.includes("secret"));
    assert.equal(saved.config.geminiKeysCount, 1);

    const genRes = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/generate", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        title: "Nowruz",
        artist: "Saadi",
        mode: "transcribe_and_clean",
        audioBase64: "data:audio/mpeg;base64,SUQz",
        audioMime: "audio/mpeg",
        language: "fa"
      })
    }), env);
    assert.equal(genRes.status, 200);
    const gen = await genRes.json();
    assert.equal(gen.synced, true);
    assert.equal(gen.modelUsed, "whisper-large-v3-turbo → gemini-2.0-flash");
    assert.ok(gen.rawWhisperLrc.includes("[00:01.50] برآمد باد صبح"));
    assert.ok(gen.rawWhisperLrc.includes("[00:05.25] به کام دوستان"));
    assert.equal(geminiCalls.length, 2);
    assert.equal(gen.attempts[0].status, 429);
    assert.equal(gen.attempts[1].ok, true);
  } finally {
    globalThis.fetch = prevFetch;
    cleanup();
  }
});

test("AI lyrics search returns full-track RadioJavan & JioSaavn results and filters <45s previews", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  const prevFetch = globalThis.fetch;
  try {
    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.includes("api.radiojavan.com/api2/search")) {
        return new Response(JSON.stringify({
          mp3s: [
            { id: "rj1", song: "Shabe Eshgh", artist: "Hayedeh", duration: 245, link: "https://www.radiojavan.com/mp3s/mp3/Hayedeh-Shabe-Eshgh" },
            { id: "rj-short", song: "Preview Clip", artist: "Hayedeh", duration: 30, link: "https://www.radiojavan.com/mp3s/mp3/short" }
          ]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("saavn.sumit.co/api/search/songs")) {
        return new Response(JSON.stringify({
          data: {
            results: [
              {
                id: "sv1",
                name: "Blinding Lights",
                primaryArtists: "The Weeknd",
                duration: "200",
                downloadUrl: [
                  { quality: "320kbps", url: "https://aac.saavncdn.com/bl-320.mp4" },
                  { quality: "160kbps", url: "https://aac.saavncdn.com/bl-160.mp4" }
                ]
              },
              {
                id: "sv-short",
                name: "Tiny Teaser",
                primaryArtists: "The Weeknd",
                duration: "25",
                downloadUrl: [{ quality: "160kbps", url: "https://aac.saavncdn.com/short.mp4" }]
              }
            ]
          }
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.telegram.org")) return prevFetch(url, init);
      return new Response("", { status: 404 });
    };

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const res = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/search?q=test", {
      headers: { cookie, "x-lr-csrf": csrf }
    }), env);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.items.length, 2);
    const rj = body.items.find((i) => i.source === "RadioJavan");
    const sv = body.items.find((i) => i.source === "JioSaavn");
    assert.ok(rj);
    assert.equal(rj.isFullTrack, true);
    assert.equal(rj.durationMs, 245000);
    assert.ok(sv);
    assert.equal(sv.isFullTrack, true);
    assert.equal(sv.audioUrl, "https://aac.saavncdn.com/bl-160.mp4");
  } finally {
    globalThis.fetch = prevFetch;
    cleanup();
  }
});

test("AI auto-track uses LRCLIB synced fast-path, publishes live, and fulfills open request without calling Whisper", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  const prevFetch = globalThis.fetch;
  let whisperCalled = false;
  try {
    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.startsWith("https://lrclib.net/api/search")) {
        return new Response(JSON.stringify([{
          id: 99,
          trackName: "Baroon",
          artistName: "Chavoshi",
          albumName: "Single",
          duration: 210,
          syncedLyrics: "[00:02.00] بارون اومد و یادم داد\n[00:06.50] تو رفتی و من موندم تنها"
        }]), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.groq.com")) {
        whisperCalled = true;
        return new Response("{}", { status: 500 });
      }
      return prevFetch(url, init);
    };

    // Seed an open lyrics request
    await worker.fetch(new Request("https://worker.test/lyrics/request", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ title: "Baroon", artist: "Chavoshi", durationMs: 210000 })
    }), env);

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    const res = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/auto-track", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ title: "Baroon", artist: "Chavoshi", durationMs: 210000, saveMode: "publish" })
    }), env);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.ok, true);
    assert.equal(body.audioSource, "LRCLIB (Synced)");
    assert.equal(body.savedAs, "publish");
    assert.equal(body.synced, true);
    assert.equal(whisperCalled, false);

    // Verify request marked fulfilled and lyric is live
    const reqList = await (await worker.fetch(new Request("https://worker.test/admin/api/lyrics/requests?status=open", {
      headers: { cookie, "x-lr-csrf": csrf }
    }), env)).json();
    assert.equal(reqList.items.length, 0);
    const lib = await (await worker.fetch(new Request("https://worker.test/admin/api/lyrics/library?q=Baroon", {
      headers: { cookie, "x-lr-csrf": csrf }
    }), env)).json();
    assert.equal(lib.items.length, 1);
  } finally {
    globalThis.fetch = prevFetch;
    cleanup();
  }
});

test("AI auto-track downloads full RadioJavan MP3, runs Whisper, falls back Gemini on 429, and saves to approval queue", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  const prevFetch = globalThis.fetch;
  try {
    const fakeMp3 = new Uint8Array(170_000);
    fakeMp3[0] = 0x49; // 'I'
    fakeMp3[1] = 0x44; // 'D'
    fakeMp3[2] = 0x33; // '3'

    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.startsWith("https://lrclib.net/api/search")) {
        return new Response("[]", { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.radiojavan.com/api2/search")) {
        return new Response(JSON.stringify({
          mp3s: [{ id: "777", song: "Gole Goldoon", artist: "Simin", duration: 220, link: "https://www.radiojavan.com/mp3s/mp3/Simin-Gole-Goldoon" }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.radiojavan.com/api2/mp3?id=777")) {
        return new Response(JSON.stringify({
          link: "https://host2.rjmusicmedia.com/media/mp3/mp3-320/Simin-Gole-Goldoon.mp3"
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("rjmusicmedia.com/media/mp3/mp3-320/Simin-Gole-Goldoon.mp3")) {
        return new Response(fakeMp3, { status: 200, headers: { "content-type": "audio/mpeg" } });
      }
      if (u === "https://api.groq.com/openai/v1/audio/transcriptions") {
        return new Response(JSON.stringify({
          text: "گل گلدون من",
          segments: [{ start: 3.1, text: "گل گلدون من" }, { start: 8.4, text: "شکسته در باد" }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.startsWith("https://generativelanguage.googleapis.com/")) {
        if (u.includes("gemini-2.5-flash:")) {
          return new Response(JSON.stringify({ error: { message: "quota exceeded" } }), { status: 429 });
        }
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: "[00:03.10] گل گلدون من\n[00:08.40] شکسته در باد" }] } }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.telegram.org")) return prevFetch(url, init);
      return new Response("", { status: 404 });
    };

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/config", {
      method: "PUT",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        groqApiKey: "gsk_test_key_999",
        groqModel: "whisper-large-v3-turbo",
        geminiApiKeys: "AIzaKey123",
        geminiModels: "gemini-2.5-flash\ngemini-2.0-flash",
        replaceGeminiKeys: true
      })
    }), env);

    const res = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/auto-track", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ title: "Gole Goldoon", artist: "Simin", durationMs: 220000, saveMode: "queue", language: "fa" })
    }), env);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.ok, true);
    assert.equal(body.audioSource, "RadioJavan");
    assert.equal(body.savedAs, "queue");
    assert.equal(body.modelUsed, "whisper-large-v3-turbo → gemini-2.0-flash");
    assert.equal(body.attempts[0].status, 429);
    assert.equal(body.attempts[1].ok, true);

    const subList = await (await worker.fetch(new Request("https://worker.test/admin/api/lyrics/submissions?status=pending", {
      headers: { cookie, "x-lr-csrf": csrf }
    }), env)).json();
    assert.equal(subList.items.length, 1);
    assert.equal(subList.items[0].source, "ai_auto");
    assert.equal(subList.items[0].title, "Gole Goldoon");
  } finally {
    globalThis.fetch = prevFetch;
    cleanup();
  }
});

test("AI auto-track finds Be Yade Ghabl - lenna on Persian music site, downloads full MP3, and returns audioUrl", async () => {
  const { env, telegramMessages, cleanup } = setupEnv();
  const prevFetch = globalThis.fetch;
  try {
    const fakeMp3 = new Uint8Array(180_000);
    fakeMp3[0] = 0x49;
    fakeMp3[1] = 0x44;
    fakeMp3[2] = 0x33;
    const mp3Url = "https://server1.musicdn.ir/Music/L/Lenna/Be.Yade.Ghabl/Lenna.Be.Yade.Ghabl.320.AlisMusic.mp3";

    globalThis.fetch = async (url, init) => {
      const u = String(url);
      if (u.startsWith("https://lrclib.net/api/search")) {
        return new Response("[]", { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("alismusic.ir/?s=")) {
        return new Response(`<html><body><a href="${mp3Url}">دانلود 320</a></body></html>`, {
          status: 200,
          headers: { "content-type": "text/html" }
        });
      }
      if (u === mp3Url) {
        return new Response(fakeMp3, { status: 200, headers: { "content-type": "audio/mpeg" } });
      }
      if (u === "https://api.groq.com/openai/v1/audio/transcriptions") {
        return new Response(JSON.stringify({
          text: "به یاد قبل هنوزم دلم تنگه",
          segments: [{ start: 2.0, text: "به یاد قبل هنوزم دلم تنگه" }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.startsWith("https://generativelanguage.googleapis.com/")) {
        return new Response(JSON.stringify({
          candidates: [{ content: { parts: [{ text: "[00:02.00] به یاد قبل هنوزم دلم تنگه" }] } }]
        }), { status: 200, headers: { "content-type": "application/json" } });
      }
      if (u.includes("api.telegram.org")) return prevFetch(url, init);
      return new Response("", { status: 404 });
    };

    const { cookie, csrf } = await loginAsAdmin(env, telegramMessages);
    await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/config", {
      method: "PUT",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({
        groqApiKey: "gsk_test_persian",
        groqModel: "whisper-large-v3-turbo",
        geminiApiKeys: "AIzaKeyPersian",
        geminiModels: "gemini-2.5-flash",
        replaceGeminiKeys: true
      })
    }), env);

    const res = await worker.fetch(new Request("https://worker.test/admin/api/lyrics/ai/auto-track", {
      method: "POST",
      headers: { cookie, "x-lr-csrf": csrf, "content-type": "application/json" },
      body: JSON.stringify({ title: "Be Yade Ghabl", artist: "lenna", saveMode: "none", language: "fa" })
    }), env);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.ok, true);
    assert.equal(body.audioSource, "AlisMusic");
    assert.equal(body.audioUrl, mp3Url);
    assert.equal(body.synced, true);
    assert.ok(body.lrcContent.includes("به یاد قبل"));
  } finally {
    globalThis.fetch = prevFetch;
    cleanup();
  }
});
