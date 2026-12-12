import test from "node:test";
import assert from "node:assert/strict";
import { pathToFileURL } from "node:url";
import path from "node:path";

const workerUrl = pathToFileURL(path.resolve("server/install-counter/worker.js")).href;

async function loadWorker() {
  return import(`${workerUrl}?test=${Date.now()}-${Math.random()}`);
}

function roomState(initialRoom, initialJam = null) {
  const values = new Map([
    ["room", initialRoom],
    ["jam", initialJam],
    ["jamStoppedAtMs", 0],
    ["commands", {}]
  ]);
  return {
    blockConcurrencyWhile: async (fn) => fn(),
    storage: {
      get: async (key) => values.get(key) ?? null,
      put: async (key, value) => {
        if (typeof key === "object") {
          for (const [name, item] of Object.entries(key)) values.set(name, item);
        } else {
          values.set(key, value);
        }
      },
      delete: async (key) => values.delete(key),
      deleteAll: async () => values.clear()
    },
    values
  };
}

test("expired Jam updates do not revive the session", async () => {
  const { SyncRoomDO } = await loadWorker();
  const now = Date.now();
  const state = roomState(
    { roomId: "room-1", roomSecret: "secret", devices: [{ deviceId: "host-1" }] },
    { roomId: "room-1", hostDeviceId: "host-1", track: { title: "old" }, serverTimeMs: now - 25 * 60 * 60 * 1000, rev: 4 }
  );
  const room = new SyncRoomDO(state, {});

  const response = await room.fetch(new Request("https://do/jam", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({ roomId: "room-1", action: "update", deviceId: "host-1", isPlaying: true })
  }));

  assert.equal(response.status, 200);
  assert.equal((await response.json()).jam, null);
  assert.equal(state.values.get("jam") ?? null, null);
});

test("Jam update from another device preserves the original host identity", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState(
    {
      roomId: "room-1",
      roomSecret: "secret",
      devices: [{ deviceId: "host-1" }, { deviceId: "guest-2" }]
    },
    {
      roomId: "room-1",
      hostDeviceId: "host-1",
      hostDeviceName: "Host phone",
      hostPlatform: "android",
      track: { title: "Track" },
      queue: [],
      queueIndex: 0,
      queueOffset: 0,
      isPlaying: true,
      positionMs: 100,
      playbackSpeed: 1,
      serverTimeMs: Date.now(),
      rev: 3
    }
  );
  const room = new SyncRoomDO(state, {});

  const response = await room.fetch(new Request("https://do/jam", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      action: "update",
      deviceId: "guest-2",
      deviceName: "Guest device",
      platform: "desktop",
      isPlaying: true
    })
  }));

  const body = await response.json();
  assert.equal(body.jam.hostDeviceId, "host-1");
  assert.equal(body.jam.hostDeviceName, "Host phone");
  assert.equal(body.jam.hostPlatform, "android");
  assert.equal(body.jam.rev, 4);
});

test("weekly submissions use D1 atomic upsert instead of KV read-modify-write", async () => {
  const { default: worker } = await loadWorker();
  const prepared = [];
  const db = {
    prepare(sql) {
      return {
        bind(...values) {
          prepared.push({ sql, values });
          return {
            run: async () => ({ success: true }),
            first: async () => ({ reporters: 1, total_plays: 10, total_minutes: 12 })
          };
        },
        batch: async () => ({ success: true })
      };
    },
    batch: async (statements) => ({ success: true, statements })
  };
  let kvWeeklyReads = 0;
  const kv = {
    async get() {
      kvWeeklyReads++;
      return null;
    },
    async put() {},
    async list() {
      return { keys: [], list_complete: true };
    }
  };

  const response = await worker.fetch(new Request("https://worker.test/listening-weekly", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      week: "2026-W50",
      installId: "11111111-2222-3333-4444-555555555555",
      totalPlays: 10,
      totalMinutes: 12
    })
  }), { DB: db, INSTALLS: kv });

  assert.equal(response.status, 200);
  assert.equal(kvWeeklyReads, 0);
  assert.ok(prepared.some(({ sql }) =>
    sql.includes("weekly_stats") && sql.includes("ON CONFLICT")
  ));
});

test("POST recommendation publish reaches the publishing handler", async () => {
  const { default: worker } = await loadWorker();
  const env = {
    ADMIN_TOKEN: "admin-secret",
    INSTALLS: {
      async put() {}
    }
  };
  const response = await worker.fetch(new Request("https://worker.test/admin/reco/publish", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: "Bearer admin-secret"
    },
    body: JSON.stringify({ version: "test-v1", items: {}, popularity: {}, artists: {} })
  }), env);

  assert.notEqual(response.status, 404);
  assert.equal(response.status, 200);
});

test("recommendation export threshold counts only active contributors", async () => {
  const { default: worker } = await loadWorker();
  let exportSql = "";
  const db = {
    prepare(sql) {
      exportSql = sql;
      return {
        bind() {
          return {
            all: async () => ({ results: [] })
          };
        }
      };
    },
    batch: async () => ({ success: true })
  };
  const response = await worker.fetch(
    new Request("https://worker.test/admin/reco/export?limit=10", {
      headers: { authorization: "Bearer admin-secret" }
    }),
    { DB: db, ADMIN_TOKEN: "admin-secret" }
  );

  assert.equal(response.status, 200);
  assert.match(
    exportSql,
    /SELECT\s+i2\.track_key[\s\S]*FROM\s+reco_interactions\s+i2[\s\S]*JOIN\s+reco_contributors\s+c2\s+ON\s+c2\.token_hash\s*=\s*i2\.contributor_hash[\s\S]*WHERE\s+c2\.revoked_at_ms\s*=\s*0[\s\S]*HAVING\s+COUNT\(DISTINCT\s+i2\.contributor_hash\)\s*>=\s*\?3/i
  );
});

test("admin crash listing merges pages and returns newest timestamp keys", async () => {
  const { default: worker } = await loadWorker();
  const env = {
    ADMIN_TOKEN: "admin-secret",
    INSTALLS: {
      async list({ cursor }) {
        if (!cursor) {
          return {
            keys: [
              { name: "crash:100:a", metadata: { at: "2026-01-01T00:00:00.000Z" } },
              { name: "crash:300:a", metadata: { at: "2026-01-03T00:00:00.000Z" } }
            ],
            list_complete: false,
            cursor: "next"
          };
        }
        return {
          keys: [
            { name: "crash:400:a", metadata: { at: "2026-01-04T00:00:00.000Z" } },
            { name: "crash:200:a", metadata: { at: "2026-01-02T00:00:00.000Z" } }
          ],
          list_complete: true
        };
      },
      async get() {
        return { type: "crash" };
      }
    }
  };

  const response = await worker.fetch(
    new Request("https://worker.test/admin/crashes?limit=3", {
      headers: { authorization: "Bearer admin-secret" }
    }),
    env
  );
  const body = await response.json();

  assert.deepEqual(body.items.map((item) => item.id), [
    "crash:400:a",
    "crash:300:a",
    "crash:200:a"
  ]);
});
