import { DatabaseSync } from "node:sqlite";

/**
 * Lightweight Cloudflare D1 shim backed by node:sqlite DatabaseSync(':memory:').
 */
export function createFakeD1() {
  const rawDb = new DatabaseSync(":memory:");

  function normalizeArgs(args) {
    return args.map((v) => {
      if (v === undefined) return null;
      if (typeof v === "boolean") return v ? 1 : 0;
      return v;
    });
  }

  function makeBound(sql, params) {
    const cleanParams = normalizeArgs(params);
    return {
      async first(colName) {
        const stmt = rawDb.prepare(sql);
        const row = stmt.get(...cleanParams);
        if (!row) return null;
        if (colName) return row[colName] ?? null;
        return { ...row };
      },
      async all() {
        const stmt = rawDb.prepare(sql);
        const rows = stmt.all(...cleanParams);
        return { results: rows.map((r) => ({ ...r })), success: true };
      },
      async run() {
        const stmt = rawDb.prepare(sql);
        const info = stmt.run(...cleanParams);
        return {
          success: true,
          meta: {
            changes: Number(info.changes ?? 0),
            last_row_id: Number(info.lastInsertRowid ?? 0)
          }
        };
      },
      async raw() {
        const stmt = rawDb.prepare(sql);
        stmt.setReturnArrays(true);
        return stmt.all(...cleanParams);
      },
      _sql: sql,
      _params: cleanParams
    };
  }

  return {
    _raw: rawDb,
    prepare(sql) {
      const bound = makeBound(sql, []);
      return {
        ...bound,
        bind(...params) {
          return makeBound(sql, params);
        }
      };
    },
    async batch(statements) {
      const results = [];
      rawDb.exec("BEGIN");
      try {
        for (const s of statements) {
          const r = await s.run();
          results.push(r);
        }
        rawDb.exec("COMMIT");
      } catch (err) {
        rawDb.exec("ROLLBACK");
        throw err;
      }
      return results;
    },
    async exec(sql) {
      rawDb.exec(sql);
      return { count: 1 };
    }
  };
}

export function createFakeKV() {
  const store = new Map();
  return {
    _store: store,
    async get(key, opts) {
      const entry = store.get(key);
      if (!entry) return null;
      return opts && opts.type === "json" ? JSON.parse(entry.value) : entry.value;
    },
    async getWithMetadata(key, opts) {
      const entry = store.get(key);
      if (!entry) return { value: null, metadata: null };
      const value = opts && opts.type === "json" ? JSON.parse(entry.value) : entry.value;
      return { value, metadata: entry.metadata ?? null };
    },
    async put(key, value, opts) {
      store.set(key, { value: String(value), metadata: opts?.metadata ?? null });
    },
    async delete(key) {
      store.delete(key);
    },
    async list({ prefix = "", limit = 1000 } = {}) {
      const keys = [];
      for (const [name, entry] of store.entries()) {
        if (name.startsWith(prefix)) {
          keys.push({ name, metadata: entry.metadata });
        }
      }
      keys.sort((a, b) => (a.name < b.name ? -1 : 1));
      return { keys: keys.slice(0, limit), list_complete: keys.length <= limit, cursor: undefined };
    }
  };
}
