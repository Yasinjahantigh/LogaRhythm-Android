#!/usr/bin/env python3
"""
Incremental local SQLite backup for LogaRhythm Cloudflare Worker D1 database.
Uses only Python 3.9+ standard library.

Example:
  python tools/admin-backup.py --base-url https://logarhythm-installs.<sub >.workers.dev --token "$ADMIN_TOKEN" --db logarhythm-backup.sqlite

Weekly Windows Task Scheduler:
  schtasks /Create /SC WEEKLY /D FRI /ST 03:00 /TN "LogaRhythmBackup" /TR "python C:\\Code\\LogaRhythm-Music-Player\\tools\\admin-backup.py --base-url https://... --token YOUR_TOKEN --db C:\\Backups\\logarhythm.sqlite"
"""

import argparse
import json
import sqlite3
import sys
import urllib.parse
import urllib.request


def api_get(base_url, token, path):
    url = base_url.rstrip("/") + path
    req = urllib.request.Request(url, headers={
        "Authorization": f"Bearer {token}",
        "Accept": "application/json, application/x-ndjson"
    })
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read().decode("utf-8"), dict(resp.headers.items())


def infer_sql_type(val):
    if isinstance(val, bool):
        return "INTEGER"
    if isinstance(val, int):
        return "INTEGER"
    if isinstance(val, float):
        return "REAL"
    return "TEXT"


def ensure_table(conn, table_name, sample_row):
    cols = []
    for k, v in sample_row.items():
        if k == "_rowid":
            cols.append('"_rowid" INTEGER PRIMARY KEY')
        else:
            cols.append(f'"{k}" {infer_sql_type(v)}')
    sql = f'CREATE TABLE IF NOT EXISTS "{table_name}" ({", ".join(cols)})'
    conn.execute(sql)
    existing = {row[1] for row in conn.execute(f'PRAGMA table_info("{table_name}")').fetchall()}
    for k, v in sample_row.items():
        if k not in existing:
            conn.execute(f'ALTER TABLE "{table_name}" ADD COLUMN "{k}" {infer_sql_type(v)}')


def main():
    parser = argparse.ArgumentParser(description="LogaRhythm D1 incremental backup to local SQLite")
    parser.add_argument("--base-url", required=True, help="Worker base URL")
    parser.add_argument("--token", required=True, help="ADMIN_TOKEN secret")
    parser.add_argument("--db", default="logarhythm-backup.sqlite", help="Local SQLite output path")
    parser.add_argument("--limit", type=int, default=1000, help="Rows per page (max 2000)")
    args = parser.parse_args()

    conn = sqlite3.connect(args.db)
    conn.execute("""
        CREATE TABLE IF NOT EXISTS _backup_state (
            table_name TEXT PRIMARY KEY,
            last_rowid INTEGER NOT NULL DEFAULT 0,
            updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
        )
    """)
    conn.commit()

    tables_raw, _ = api_get(args.base_url, args.token, "/admin/api/export/tables")
    tables_info = json.loads(tables_raw).get("tables", [])
    print(f"Found {len(tables_info)} exportable tables.")

    total_rows_synced = 0
    for info in tables_info:
        name = info["name"]
        row = conn.execute("SELECT last_rowid FROM _backup_state WHERE table_name = ?", (name,)).fetchone()
        after_rowid = int(row[0]) if row else 0
        synced_for_table = 0

        while True:
            qs = urllib.parse.urlencode({
                "table": name,
                "afterRowid": after_rowid,
                "limit": min(2000, max(1, args.limit)),
                "format": "ndjson"
            })
            body, headers = api_get(args.base_url, args.token, f"/admin/api/export?{qs}")
            lower_headers = {k.lower(): v for k, v in headers.items()}
            lines = [ln for ln in body.splitlines() if ln.strip()]

            if lines:
                parsed = [json.loads(ln) for ln in lines]
                ensure_table(conn, name, parsed[0])
                cols = list(parsed[0].keys())
                placeholders = ", ".join(["?"] * len(cols))
                col_list = ", ".join([f'"{c}"' for c in cols])
                sql = f'INSERT OR REPLACE INTO "{name}" ({col_list}) VALUES ({placeholders})'
                conn.executemany(sql, [[r.get(c) for c in cols] for r in parsed])
                synced_for_table += len(parsed)
                total_rows_synced += len(parsed)

            next_rowid = int(lower_headers.get("x-next-rowid", after_rowid))
            done = lower_headers.get("x-done", "1") == "1"
            after_rowid = next_rowid
            conn.execute(
                "INSERT INTO _backup_state (table_name, last_rowid, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) "
                "ON CONFLICT(table_name) DO UPDATE SET last_rowid = excluded.last_rowid, updated_at = CURRENT_TIMESTAMP",
                (name, after_rowid)
            )
            conn.commit()

            if done:
                break

        if synced_for_table > 0:
            print(f"  {name}: +{synced_for_table} rows (cursor={after_rowid})")

    api_get(args.base_url, args.token, "/admin/api/export?final=1")
    conn.close()
    print(f"Backup complete. Total new/updated rows: {total_rows_synced}")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"Backup failed: {exc}", file=sys.stderr)
        sys.exit(1)
