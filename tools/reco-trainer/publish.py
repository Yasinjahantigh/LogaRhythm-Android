#!/usr/bin/env python3
"""Publish a trained bundle to the LogaRhythm worker (separate from training).

    python publish.py --base-url https://logarhythm-installs.yasinjahantigh.workers.dev \\
        --token "$ADMIN_TOKEN" --bundle bundle.json

The admin token is read from the environment or the argument; it must never ship in the app.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.request

MAX_BUNDLE_BYTES = 8 * 1024 * 1024


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default=os.environ.get("LOGA_BASE_URL", ""))
    parser.add_argument("--token", default=os.environ.get("ADMIN_TOKEN", ""))
    parser.add_argument("--bundle", default="bundle.json")
    args = parser.parse_args(argv)

    if not args.base_url or not args.token:
        parser.error("--base-url and --token (or LOGA_BASE_URL / ADMIN_TOKEN) are required")

    with open(args.bundle, "rb") as handle:
        raw = handle.read()
    if len(raw) > MAX_BUNDLE_BYTES:
        print(f"bundle is {len(raw)} bytes; worker limit is {MAX_BUNDLE_BYTES}", file=sys.stderr)
        return 2
    payload = json.loads(raw.decode("utf-8"))
    if not payload.get("version") or not isinstance(payload.get("items"), dict):
        print("bundle needs a version and an items object", file=sys.stderr)
        return 2

    request = urllib.request.Request(
        f"{args.base_url.rstrip('/')}/admin/reco/publish",
        data=raw,
        headers={
            "Authorization": f"Bearer {args.token}",
            "Content-Type": "application/json; charset=utf-8",
            "Accept": "application/json",
        },
        method="POST",
    )
    with urllib.request.urlopen(request, timeout=180) as response:
        print(response.read().decode("utf-8"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))