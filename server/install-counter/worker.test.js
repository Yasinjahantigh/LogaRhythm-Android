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

test("sync rejects unsupported protocol versions explicitly", async () => {
  const { default: worker } = await loadWorker();
  const response = await worker.fetch(new Request("https://worker.test/sync/push", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ roomId: "room-1", protocolVersion: 2 })
  }), {});
  assert.equal(response.status, 426);
  assert.match((await response.json()).error, /protocolVersion/i);
});

test("entity-capable push assigns stable IDs, revisions and server cursors", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    syncCursor: 0,
    entityRegistry: { byId: {}, byKey: {} },
    devices: [{ deviceId: "device-1", deviceName: "Device 1", tracks: [], playlists: [] }]
  });
  const room = new SyncRoomDO(state, {});
  const push = (tracks, playlists) => room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_cursor_v1"],
      tracks,
      playlists
    })
  }));
  const firstResponse = await push(
    [{ title: "Track", artist: "Artist" }],
    [{ name: "Mix", tracks: [{ title: "Track", artist: "Artist" }] }]
  );
  assert.equal(firstResponse.status, 200);
  const firstBody = await firstResponse.json();
  const firstDevice = firstBody.room.devices[0];
  const track = firstDevice.tracks[0];
  const playlist = firstDevice.playlists[0];

  assert.ok(track.entityId);
  assert.equal(track.revision, 1);
  assert.ok(track.cursor > 0);
  assert.ok(playlist.entityId);
  assert.equal(playlist.revision, 1);
  assert.ok(playlist.cursor > 0);
  assert.equal(firstBody.nextCursor, Math.max(track.cursor, playlist.cursor));

  const secondResponse = await push(
    [{ title: "Track", artist: "Artist", album: "Album 2", entityId: track.entityId, revision: track.revision }],
    [{
      name: "Mix 2",
      entityId: playlist.entityId,
      revision: playlist.revision,
      tracks: [{ title: "Track", artist: "Artist", album: "Album 2", entityId: track.entityId, revision: track.revision }]
    }]
  );
  const secondBody = await secondResponse.json();
  const secondTrack = secondBody.room.devices[0].tracks[0];
  const secondPlaylist = secondBody.room.devices[0].playlists[0];
  assert.equal(secondTrack.entityId, track.entityId);
  assert.equal(secondTrack.revision, 2);
  assert.ok(secondTrack.cursor > track.cursor);
  assert.equal(secondPlaylist.entityId, playlist.entityId);
  assert.equal(secondPlaylist.revision, 2);
  assert.ok(secondPlaylist.cursor > playlist.cursor);

  const pullResponse = await room.fetch(new Request(
    "https://do/pull?room=room-1&deviceId=device-1&protocolVersion=1&capabilities=sync_entity_ids_v1%2Csync_cursor_v1",
    { headers: { authorization: "Bearer secret" } }
  ));
  const pullBody = await pullResponse.json();
  for (const ref of [
    ...pullBody.room.devices[0].tracks,
    ...pullBody.room.devices[0].playlists,
    ...pullBody.room.devices[0].playlists.flatMap((item) => item.tracks)
  ]) {
    assert.ok(ref.entityId);
    assert.ok(Number.isSafeInteger(ref.revision) && ref.revision > 0);
    assert.ok(Number.isSafeInteger(ref.cursor) && ref.cursor > 0);
  }
});

test("entity pushes reject stale revisions and client-supplied cursors", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    syncCursor: 5,
    entityRegistry: {
      byId: { "track-1": { entityType: "track", entityId: "track-1", entityKey: "track:artist::track", revision: 3, cursor: 5 } },
      byKey: { "track:artist::track": "track-1" }
    },
    devices: [{ deviceId: "device-1", tracks: [], playlists: [] }]
  });
  const room = new SyncRoomDO(state, {});
  const base = {
    roomId: "room-1",
    deviceId: "device-1",
    protocolVersion: 1,
    capabilities: ["sync_entity_ids_v1"]
  };
  const stale = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      ...base,
      tracks: [{ title: "Track", artist: "Artist", entityId: "track-1", revision: 2 }]
    })
  }));
  assert.equal(stale.status, 409);

  const withCursor = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      ...base,
      tracks: [{ title: "Track", artist: "Artist", entityId: "track-1", revision: 3, cursor: 5 }]
    })
  }));
  assert.equal(withCursor.status, 400);
});

test("favorite updates are versioned state and never become tombstones", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    devices: [{ deviceId: "device-1", tracks: [], playlists: [], favorites: [] }]
  });
  const room = new SyncRoomDO(state, {});
  const push = (favorite, tracks = []) => room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_tombstones_v1", "sync_cursor_v1"],
      tracks,
      favorites: [favorite]
    })
  }));
  const first = await (await push(
    { title: "Track", artist: "Artist", isFavorite: true },
    [{ title: "Track", artist: "Artist" }]
  )).json();
  const favorite = first.room.devices[0].favorites[0];
  assert.equal(first.room.devices[0].tracks[0].entityId, favorite.entityId);
  const second = await (await push({
    title: "Track",
    artist: "Artist",
    isFavorite: false,
    entityId: favorite.entityId,
    revision: favorite.revision
  }, [{
    title: "Track",
    artist: "Artist",
    entityId: favorite.entityId,
    revision: favorite.revision
  }])).json();
  const updatedFavorite = second.room.devices[0].favorites[0];
  const updatedTrack = second.room.devices[0].tracks[0];
  assert.equal(updatedFavorite.entityId, favorite.entityId);
  assert.equal(updatedFavorite.revision, favorite.revision + 1);
  assert.equal(updatedFavorite.isFavorite, false);
  assert.equal(updatedTrack.entityId, updatedFavorite.entityId);
  assert.equal(updatedTrack.isFavorite, false);
  assert.deepEqual(second.tombstones, []);
});

test("command submission is idempotent and terminal ACK removes the command", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    devices: [{ deviceId: "sender" }, { deviceId: "receiver" }]
  });
  const room = new SyncRoomDO(state, {});
  const commandBody = {
    roomId: "room-1",
    fromDeviceId: "sender",
    targetDeviceId: "receiver",
    commandId: "opaque-command-id-01",
    command: "play",
    protocolVersion: 1,
    capabilities: ["sync_command_ack_v1"]
  };
  const submit = () => room.fetch(new Request("https://do/command", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify(commandBody)
  }));
  const first = await submit();
  const firstBody = await first.json();
  const duplicate = await submit();
  const duplicateBody = await duplicate.json();
  assert.equal(firstBody.commandId, commandBody.commandId);
  assert.equal(duplicateBody.commandId, commandBody.commandId);
  assert.equal(duplicateBody.duplicate, true);

  const pull = () => room.fetch(new Request(
    "https://do/pull?room=room-1&deviceId=receiver&protocolVersion=1&capabilities=sync_command_ack_v1",
    { headers: { authorization: "Bearer secret" } }
  ));
  assert.equal((await (await pull()).json()).pendingCommands.length, 1);

  const ack = await room.fetch(new Request("https://do/command/ack", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      commandId: commandBody.commandId,
      targetDeviceId: "receiver",
      outcome: "applied",
      protocolVersion: 1,
      capabilities: ["sync_command_ack_v1"]
    })
  }));
  assert.equal(ack.status, 200);
  const ackBody = await ack.json();
  assert.deepEqual(Object.keys(ackBody).sort(), ["ackedAtMs", "commandId", "ok"]);
  const repeatedAck = await room.fetch(new Request("https://do/command/ack", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      commandId: commandBody.commandId,
      targetDeviceId: "receiver",
      outcome: "applied",
      protocolVersion: 1,
      capabilities: ["sync_command_ack_v1"]
    })
  }));
  assert.equal((await repeatedAck.json()).ackedAtMs, ackBody.ackedAtMs);
  assert.equal((await (await pull()).json()).pendingCommands.length, 0);
});

test("retryable command ACK schedules bounded retry using command-type TTL", async () => {
  const { SyncRoomDO } = await loadWorker();
  const originalNow = Date.now;
  let now = 1_800_000_000_000;
  Date.now = () => now;
  try {
    const state = roomState({
      roomId: "room-1",
      roomSecret: "secret",
      devices: [{ deviceId: "sender" }, { deviceId: "receiver" }]
    });
    const room = new SyncRoomDO(state, {});
    await room.fetch(new Request("https://do/command", {
      method: "POST",
      headers: { authorization: "Bearer secret", "content-type": "application/json" },
      body: JSON.stringify({
        roomId: "room-1",
        fromDeviceId: "sender",
        targetDeviceId: "receiver",
        commandId: "opaque-seek-command",
        command: "seek",
        protocolVersion: 1,
        capabilities: ["sync_command_ack_v1"]
      })
    }));
    const pull = async () => {
      const response = await room.fetch(new Request(
        "https://do/pull?room=room-1&deviceId=receiver&protocolVersion=1&capabilities=sync_command_ack_v1",
        { headers: { authorization: "Bearer secret" } }
      ));
      return (await response.json()).pendingCommands;
    };
    assert.equal((await pull()).length, 1);
    await room.fetch(new Request("https://do/command/ack", {
      method: "POST",
      headers: { authorization: "Bearer secret", "content-type": "application/json" },
      body: JSON.stringify({
        roomId: "room-1",
        commandId: "opaque-seek-command",
        targetDeviceId: "receiver",
        outcome: "retryable",
        detail: "temporarily unavailable",
        protocolVersion: 1,
        capabilities: ["sync_command_ack_v1"]
      })
    }));
    assert.equal((await pull()).length, 0);
    now += 1_000;
    assert.equal((await pull()).length, 1);
    now += 16_000;
    assert.equal((await pull()).length, 0);
  } finally {
    Date.now = originalNow;
  }
});

test("duplicate ACK after retry exhaustion replays a durable timestamp without redelivery", async () => {
  const { SyncRoomDO } = await loadWorker();
  const originalNow = Date.now;
  let now = 1_800_000_000_000;
  Date.now = () => now;
  try {
    const state = roomState({
      roomId: "room-1",
      roomSecret: "secret",
      devices: [{ deviceId: "sender" }, { deviceId: "receiver" }]
    });
    let room = new SyncRoomDO(state, {});
    const commandId = "opaque-exhausted-command";
    await room.fetch(new Request("https://do/command", {
      method: "POST",
      headers: { authorization: "Bearer secret", "content-type": "application/json" },
      body: JSON.stringify({
        roomId: "room-1",
        fromDeviceId: "sender",
        targetDeviceId: "receiver",
        commandId,
        command: "play",
        protocolVersion: 1,
        capabilities: ["sync_command_ack_v1"]
      })
    }));

    const pull = async () => {
      const response = await room.fetch(new Request(
        "https://do/pull?room=room-1&deviceId=receiver&protocolVersion=1&capabilities=sync_command_ack_v1",
        { headers: { authorization: "Bearer secret" } }
      ));
      return (await response.json()).pendingCommands;
    };
    const ack = () => room.fetch(new Request("https://do/command/ack", {
      method: "POST",
      headers: { authorization: "Bearer secret", "content-type": "application/json" },
      body: JSON.stringify({
        roomId: "room-1",
        commandId,
        targetDeviceId: "receiver",
        outcome: "retryable",
        protocolVersion: 1,
        capabilities: ["sync_command_ack_v1"]
      })
    }));

    let finalAck;
    for (let attempt = 1; attempt <= 5; attempt++) {
      const pending = await pull();
      assert.equal(pending.length, 1, `expected delivery attempt ${attempt}`);
      const response = await ack();
      assert.equal(response.status, 200);
      finalAck = await response.json();
      assert.ok(Number.isSafeInteger(finalAck.ackedAtMs));
      if (attempt < 5) now += Math.min(1000 * (2 ** (attempt - 1)), 15_000);
    }

    room = new SyncRoomDO(state, {});
    const duplicateResponse = await ack();
    assert.equal(duplicateResponse.status, 200);
    const duplicateAck = await duplicateResponse.json();
    assert.deepEqual(duplicateAck, {
      ok: true,
      commandId,
      ackedAtMs: finalAck.ackedAtMs
    });
    assert.deepEqual(await pull(), []);
  } finally {
    Date.now = originalNow;
  }
});

test("tombstones flow by cursor and are retained until all active devices ACK", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    syncCursor: 4,
    devices: [
      { deviceId: "device-1", lastSeenAtMs: Date.now(), syncCursor: 0 },
      { deviceId: "device-2", lastSeenAtMs: Date.now(), syncCursor: 0 }
    ],
    tombstones: []
  });
  const room = new SyncRoomDO(state, {});
  const push = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_tombstones_v1", "sync_cursor_v1"],
      tracks: [{ title: "Track", artist: "Artist" }]
    })
  }));
  const firstPushBody = await push.json();
  const trackId = firstPushBody.room.devices[0].tracks[0].entityId;
  const tombstonePush = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_tombstones_v1", "sync_cursor_v1"],
      tombstones: [{ entityType: "track", entityId: trackId, deviceId: "device-1" }]
    })
  }));
  const pushBody = await tombstonePush.json();
  const cursor = pushBody.nextCursor;
  assert.ok(cursor > 4);

  const pull = async (afterCursor) => room.fetch(new Request(
    `https://do/pull?room=room-1&deviceId=device-1&protocolVersion=1&capabilities=sync_tombstones_v1%2Csync_cursor_v1&afterCursor=${afterCursor}`,
    { headers: { authorization: "Bearer secret" } }
  ));
  let pullBody = await (await pull(4)).json();
  assert.equal(pullBody.tombstones.length, 1);
  assert.equal(pullBody.tombstones[0].entityType, "track");
  assert.equal(pullBody.tombstones[0].entityId, trackId);
  assert.ok(pullBody.tombstones[0].tombstoneId);
  assert.equal(pullBody.tombstones[0].cursor, cursor);
  assert.equal(pullBody.tombstones[0].deletedAtMs > 0, true);

  const ackCursor = async (deviceId) => room.fetch(new Request("https://do/cursor/ack", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId,
      cursor,
      protocolVersion: 1,
      capabilities: ["sync_tombstones_v1", "sync_cursor_v1"]
    })
  }));
  await ackCursor("device-1");
  pullBody = await (await pull(4)).json();
  assert.equal(pullBody.tombstones.length, 1);
  await ackCursor("device-2");
  pullBody = await (await pull(4)).json();
  assert.equal(pullBody.tombstones.length, 0);
  assert.equal(pullBody.fullSnapshotRequired, true);
});

test("playlist membership removal updates the playlist without a scoped tombstone", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    devices: [{ deviceId: "device-1", tracks: [], playlists: [], favorites: [] }]
  });
  const room = new SyncRoomDO(state, {});
  const firstResponse = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_tombstones_v1", "sync_cursor_v1"],
      playlists: [{ name: "Mix", tracks: [{ title: "Track", artist: "Artist" }] }]
    })
  }));
  const firstBody = await firstResponse.json();
  const playlist = firstBody.room.devices[0].playlists[0];
  const secondResponse = await room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_tombstones_v1", "sync_cursor_v1"],
      playlists: [{
        name: "Mix",
        entityId: playlist.entityId,
        revision: playlist.revision,
        tracks: []
      }]
    })
  }));
  const secondBody = await secondResponse.json();
  const updated = secondBody.room.devices[0].playlists[0];
  assert.equal(updated.entityId, playlist.entityId);
  assert.equal(updated.revision, playlist.revision + 1);
  assert.deepEqual(updated.tracks, []);
  assert.deepEqual(secondBody.tombstones, []);
});

test("account sync delta returns server entity IDs and an account cursor", async () => {
  const { default: worker } = await loadWorker();
  const entities = new Map();
  let cursor = 0;
  const db = {
    prepare(sql) {
      return {
        bind(...values) {
          return {
            async first() {
              if (sql.includes("FROM account_tokens WHERE token_hash")) {
                return { account_id: "account-1", device_id: "device-1" };
              }
              if (sql.includes("UPDATE account_sync_state") && sql.includes("RETURNING cursor")) {
                cursor++;
                return { cursor };
              }
              if (sql.includes("FROM account_sync_entities") && sql.includes("entity_id =")) {
                return [...entities.values()].find((item) =>
                  item.account_id === values[0] && item.entity_id === values[1]
                ) || null;
              }
              if (sql.includes("FROM account_sync_entities") && sql.includes("entity_key =")) {
                return entities.get(`${values[0]}:${values[1]}:${values[2]}`) || null;
              }
              if (sql.includes("FROM account_sync_state")) return { cursor };
              return null;
            },
            async run() {
              if (sql.includes("INSERT INTO account_sync_entities")) {
                const [account_id, entity_type, entity_key, entity_id, entity_cursor, data_json] = values;
                entities.set(`${account_id}:${entity_type}:${entity_key}`, {
                  account_id,
                  entity_type,
                  entity_key,
                  entity_id,
                  revision: 1,
                  cursor: entity_cursor,
                  data_json
                });
                return { meta: { changes: 1 } };
              }
              if (sql.includes("UPDATE account_sync_entities")) {
                const [entity_key, entity_cursor, data_json, account_id, entity_id, revision] = values;
                const row = [...entities.values()].find((item) =>
                  item.account_id === account_id && item.entity_id === entity_id
                );
                if (!row || row.revision !== revision) return { meta: { changes: 0 } };
                row.revision++;
                row.entity_key = entity_key;
                row.cursor = entity_cursor;
                row.data_json = data_json;
                return { meta: { changes: 1 } };
              }
              return { meta: { changes: 1 } };
            },
            async all() {
              if (sql.includes("FROM account_sync_entities")) {
                return {
                  results: [...entities.values()]
                    .filter((item) => item.account_id === values[0] && item.cursor > values[1])
                    .sort((a, b) => a.cursor - b.cursor)
                };
              }
              return { results: [] };
            }
          };
        }
      };
    },
    async batch() {
      return { success: true };
    }
  };
  const response = await worker.fetch(new Request("https://worker.test/account/sync", {
    method: "POST",
    headers: {
      authorization: "Bearer token",
      "content-type": "application/json"
    },
    body: JSON.stringify({
      deviceId: "device-1",
      sinceCursor: 0,
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_cursor_v1"],
      playlists: [{
        name: "Mix",
        tracks: [{ title: "Track", artist: "Artist" }]
      }],
      favorites: [{ title: "Track", artist: "Artist", isFavorite: true }]
    })
  }), { DB: db });

  assert.equal(response.status, 200);
  const body = await response.json();
  assert.ok(body.nextCursor > 0);
  assert.ok(body.playlists[0].entityId);
  assert.equal(body.playlists[0].revision, 1);
  assert.ok(body.playlists[0].cursor > 0);
  assert.ok(body.playlists[0].tracks[0].entityId);
  assert.equal(body.playlists[0].tracks[0].revision, 2);
  assert.ok(body.playlists[0].tracks[0].cursor > 0);
  assert.equal(body.favorites[0].entityId, body.playlists[0].tracks[0].entityId);
  assert.equal(body.favorites[0].isFavorite, true);

  const updatedResponse = await worker.fetch(new Request("https://worker.test/account/sync", {
    method: "POST",
    headers: {
      authorization: "Bearer token",
      "content-type": "application/json"
    },
    body: JSON.stringify({
      deviceId: "device-1",
      sinceCursor: 0,
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_cursor_v1"],
      favorites: [{
        title: "Track",
        artist: "Artist",
        isFavorite: false,
        entityId: body.favorites[0].entityId,
        revision: body.favorites[0].revision
      }]
    })
  }), { DB: db });
  assert.equal(updatedResponse.status, 200);
  const updatedBody = await updatedResponse.json();
  assert.equal(updatedBody.favorites[0].entityId, body.favorites[0].entityId);
  assert.equal(updatedBody.favorites[0].revision, body.favorites[0].revision + 1);
  assert.equal(updatedBody.favorites[0].isFavorite, false);
  assert.equal(updatedBody.playlists[0].tracks[0].revision, updatedBody.favorites[0].revision);

  const staleResponse = await worker.fetch(new Request("https://worker.test/account/sync", {
    method: "POST",
    headers: {
      authorization: "Bearer token",
      "content-type": "application/json"
    },
    body: JSON.stringify({
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_cursor_v1"],
      favorites: [{
        title: "Track",
        artist: "Artist",
        isFavorite: true,
        entityId: body.favorites[0].entityId,
        revision: body.favorites[0].revision
      }]
    })
  }), { DB: db });
  assert.equal(staleResponse.status, 409);
});

test("legacy commands survive a negotiated receiver without silent drops", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    devices: [
      { deviceId: "sender", lastSeenAtMs: Date.now(), syncCursor: 0 },
      { deviceId: "receiver", lastSeenAtMs: Date.now(), syncCursor: 0 }
    ]
  });
  const room = new SyncRoomDO(state, {});

  // Sender still runs the pre-ACK protocol: no commandId, no receipt, no expiry.
  const sendResponse = await room.fetch(new Request("https://do/command", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      fromDeviceId: "sender",
      targetDeviceId: "receiver",
      command: "play"
    })
  }));
  assert.equal(sendResponse.status, 200);
  assert.equal((await sendResponse.json()).ok, true);

  const pull = async () => room.fetch(new Request(
    "https://do/pull?room=room-1&deviceId=receiver&protocolVersion=1&capabilities=sync_command_ack_v1%2Csync_cursor_v1",
    { headers: { authorization: "Bearer secret" } }
  ));
  const firstPull = await (await pull()).json();
  assert.equal(firstPull.pendingCommands.length, 1);
  const delivered = firstPull.pendingCommands[0];
  assert.ok(delivered.commandId, "legacy command must gain a stable id");
  assert.equal(delivered.command, "play");

  // No redelivery before the retry backoff elapses, then the ACK settles it.
  const secondPull = await (await pull()).json();
  assert.equal(secondPull.pendingCommands.length, 0);

  const ackResponse = await room.fetch(new Request("https://do/command/ack", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      commandId: delivered.commandId,
      targetDeviceId: "receiver",
      outcome: "applied",
      protocolVersion: 1,
      capabilities: ["sync_command_ack_v1"]
    })
  }));
  assert.equal(ackResponse.status, 200);
  const ackBody = await ackResponse.json();
  assert.ok(ackBody.ackedAtMs > 0);

  const duplicateAck = await (await room.fetch(new Request("https://do/command/ack", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      commandId: delivered.commandId,
      targetDeviceId: "receiver",
      outcome: "applied",
      protocolVersion: 1,
      capabilities: ["sync_command_ack_v1"]
    })
  }))).json();
  assert.equal(duplicateAck.ackedAtMs, ackBody.ackedAtMs);
  assert.equal((await (await pull()).json()).pendingCommands.length, 0);
});

test("partial playlist pushes never auto-tombstone server playlists", async () => {
  const { SyncRoomDO } = await loadWorker();
  const state = roomState({
    roomId: "room-1",
    roomSecret: "secret",
    devices: [{ deviceId: "device-1", tracks: [], playlists: [], favorites: [] }],
    tombstones: []
  });
  const room = new SyncRoomDO(state, {});
  const push = (body) => room.fetch(new Request("https://do/push", {
    method: "POST",
    headers: { authorization: "Bearer secret", "content-type": "application/json" },
    body: JSON.stringify({
      roomId: "room-1",
      deviceId: "device-1",
      protocolVersion: 1,
      capabilities: ["sync_entity_ids_v1", "sync_tombstones_v1", "sync_cursor_v1"],
      ...body
    })
  }));
  const pullTombstones = async () => {
    const response = await room.fetch(new Request(
      "https://do/pull?room=room-1&deviceId=device-1&protocolVersion=1&capabilities=sync_tombstones_v1%2Csync_cursor_v1&afterCursor=0",
      { headers: { authorization: "Bearer secret" } }
    ));
    return (await response.json()).tombstones;
  };

  const first = await push({ playlists: [{ name: "Mix", tracks: [] }] });
  assert.equal(first.status, 200);
  const playlistId = (await first.json()).room.devices[0].playlists[0].entityId;
  assert.ok(playlistId);
  assert.deepEqual(await pullTombstones(), []);

  // A favorite-only (partial) push must not delete the server playlist.
  const partialPush = await push({ favorites: [] });
  assert.equal(partialPush.status, 200);
  assert.deepEqual(await pullTombstones(), []);

  // Only an explicit complete snapshot may tombstone the absent playlist.
  const completePush = await push({ playlists: [], playlistSnapshotComplete: true });
  assert.equal(completePush.status, 200);
  const tombstones = await pullTombstones();
  assert.equal(tombstones.length, 1);
  assert.equal(tombstones[0].entityType, "playlist");
  assert.equal(tombstones[0].entityId, playlistId);
});


function fakeLyricsKv() {
  const values = new Map();
  return {
    values,
    async get(key, options) {
      const raw = values.get(key);
      if (raw == null) return null;
      return options && options.type === "json" ? JSON.parse(raw) : raw;
    },
    async put(key, value) { values.set(key, String(value)); },
    async delete(key) { values.delete(key); }
  };
}

test("lyrics contribution infers synced from timestamps and never downgrades better entries", async () => {
  const { default: worker } = await loadWorker();
  const env = { INSTALLS: fakeLyricsKv() };
  const contribute = (body) => worker.fetch(new Request("https://worker.test/lyrics/contribute", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body)
  }), env);
  const lookup = async (title, artist) => {
    const response = await worker.fetch(
      new Request(`https://worker.test/lyrics/lookup?title=${encodeURIComponent(title)}&artist=${encodeURIComponent(artist)}`),
      env
    );
    return response.json();
  };

  const syncedLrc = "[00:10.00]First synced line here\n[00:20.00]Second synced line here";
  const first = await contribute({
    title: "Song", artist: "Artist", durationMs: 180000, lrcContent: syncedLrc, synced: false
  });
  assert.equal(first.status, 200);
  assert.equal((await first.json()).synced, true);

  const plainLrc = "Plain lyrics that are deliberately much longer than the synced copy ".repeat(4);
  const plainResponse = await contribute({
    title: "Song", artist: "Artist", durationMs: 180000, lrcContent: plainLrc, synced: true
  });
  assert.equal(plainResponse.status, 200);
  const plainBody = await plainResponse.json();
  assert.equal(plainBody.synced, true);
  assert.equal(plainBody.retainedExisting, true);

  let hit = await lookup("Song", "Artist");
  assert.equal(hit.found, true);
  assert.equal(hit.synced, true);
  assert.equal(hit.lrcContent, syncedLrc);

  const shorterSynced = await contribute({
    title: "Song", artist: "Artist", durationMs: 180000, lrcContent: "[00:10.00]Short synced", synced: true
  });
  assert.equal((await shorterSynced.json()).retainedExisting, true);
  hit = await lookup("Song", "Artist");
  assert.equal(hit.lrcContent, syncedLrc);

  const betterSynced = "[00:10.00]First synced line here\n[00:20.00]Second synced line here\n[00:30.00]Third synced line here";
  const longerResponse = await contribute({
    title: "Song", artist: "Artist", durationMs: 180000, lrcContent: betterSynced, synced: false
  });
  const longerBody = await longerResponse.json();
  assert.equal(longerBody.retainedExisting, false);
  assert.equal(longerBody.synced, true);
  hit = await lookup("Song", "Artist");
  assert.equal(hit.lrcContent, betterSynced);
  assert.equal(hit.contributorCount, 2);
});
