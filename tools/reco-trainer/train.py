#!/usr/bin/env python3
"""Offline trainer for LogaRhythm's collective recommendation slice.

Runs on the developer machine only. It never runs inside the Cloudflare Worker and it never
touches a user device. Input is the admin export of anonymous interactions; output is a small,
versioned JSON bundle of precomputed Top-K neighbours plus popularity and artist fallback scores.

    python train.py --selftest
    python train.py --base-url https://logarhythm-installs.yasinjahantigh.workers.dev \\
        --token "$ADMIN_TOKEN" --since 0 --out bundle.json --eval

Standard library only; no numpy, no pandas.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import sys
import time
import urllib.parse
import urllib.request
from collections import Counter, defaultdict
from dataclasses import dataclass
from datetime import datetime, timezone

TOP_K = 20
SESSION_GAP_MS = 30 * 60 * 1000
SHRINK = 5.0
ALPHA = 0.5
ARTIST_EDGE = 0.15
MAX_REPEAT_WEIGHT = 2.0
MIN_INTERACTIONS = 200
MIN_CONTRIBUTORS = 5


@dataclass
class Row:
    contributor: str
    track_key: str
    event_ts: int
    weight: float
    completed: bool
    artist_key: str
    title: str


def artist_of(track_key: str) -> str:
    parts = track_key.split("::")
    return parts[1] if len(parts) >= 3 else ""


def fetch_export(base_url: str, token: str, since: int, until: int) -> list[Row]:
    rows: list[Row] = []
    seen: set[tuple[str, str, int]] = set()
    cursor_since = since
    while True:
        query = urllib.parse.urlencode(
            {"since": cursor_since, "until": until, "limit": 5000}
        )
        request = urllib.request.Request(
            f"{base_url.rstrip('/')}/admin/reco/export?{query}",
            headers={"Authorization": f"Bearer {token}", "Accept": "application/json"},
        )
        with urllib.request.urlopen(request, timeout=120) as response:
            payload = json.loads(response.read().decode("utf-8"))
        batch = payload.get("rows") or []
        if not batch:
            break
        for item in batch:
            key = str(item.get("track_key") or "")
            identity = (str(item.get("contributor_hash") or ""), key, int(item.get("event_ts") or 0))
            if identity in seen:
                continue
            seen.add(identity)
            rows.append(
                Row(
                    contributor=str(item.get("contributor_hash") or ""),
                    track_key=key,
                    event_ts=int(item.get("event_ts") or 0),
                    weight=float(item.get("weight") or 0.0),
                    completed=bool(item.get("completed")),
                    artist_key=artist_of(key),
                    title=str(item.get("title") or ""),
                )
            )
        last_ts = int(batch[-1].get("event_ts") or cursor_since)
        if len(batch) < 5000 or last_ts <= cursor_since:
            break
        cursor_since = last_ts
    return rows


def cap_repeats(rows: list[Row]) -> list[Row]:
    """One listener cannot dominate a track by looping it."""
    totals: dict[tuple[str, str], float] = defaultdict(float)
    out: list[Row] = []
    for row in rows:
        if row.weight == 0 or not row.contributor or not row.track_key:
            continue
        key = (row.contributor, row.track_key)
        if totals[key] >= MAX_REPEAT_WEIGHT:
            continue
        if row.weight > 0:
            allowed = min(row.weight, MAX_REPEAT_WEIGHT - totals[key])
            totals[key] += allowed
            out.append(Row(row.contributor, row.track_key, row.event_ts, allowed, row.completed, row.artist_key, row.title))
        else:
            totals[key] += 0.0
            out.append(row)
    return out


def popularity_scores(rows: list[Row]) -> dict[str, float]:
    scores: dict[str, float] = defaultdict(float)
    for row in rows:
        scores[row.track_key] += row.weight
    return {k: max(0.0, v) for k, v in scores.items() if v > 0}


def cooccurrence(rows: list[Row]) -> dict[str, dict[str, float]]:
    by_contributor: dict[str, list[Row]] = defaultdict(list)
    for row in rows:
        if row.weight > 0:
            by_contributor[row.contributor].append(row)

    pair_scores: dict[str, dict[str, float]] = defaultdict(lambda: defaultdict(float))
    for sessions in by_contributor.values():
        sessions.sort(key=lambda r: r.event_ts)
        for i in range(len(sessions)):
            a = sessions[i]
            j = i + 1
            while j < len(sessions):
                b = sessions[j]
                if b.event_ts - a.event_ts > SESSION_GAP_MS:
                    break
                if a.track_key != b.track_key:
                    w = min(abs(a.weight), abs(b.weight))
                    pair_scores[a.track_key][b.track_key] += w
                    pair_scores[b.track_key][a.track_key] += w
                j += 1

    # Use popularity as the per-track scale so a single obsessive listener cannot inflate a pair.
    popular = popularity_scores(rows)
    normalised: dict[str, dict[str, float]] = {}
    for seed, neighbours in pair_scores.items():
        base_seed = popular.get(seed, 1.0)
        scored: dict[str, float] = {}
        for other, raw in neighbours.items():
            base_other = popular.get(other, 1.0)
            score = raw / ((base_seed ** ALPHA) * (base_other ** ALPHA) + SHRINK)
            if score > 0:
                scored[other] = score
        if scored:
            normalised[seed] = scored
    return normalised


def add_artist_fallback(edges: dict[str, dict[str, float]], rows: list[Row], limit: int = 5) -> None:
    top_by_artist: dict[str, list[str]] = defaultdict(list)
    popularity = popularity_scores(rows)
    for key in sorted(popularity, key=popularity.get, reverse=True):
        artist = artist_of(key)
        if not artist:
            continue
        bucket = top_by_artist[artist]
        if len(bucket) < limit and key not in bucket:
            bucket.append(key)
    for tracks in top_by_artist.values():
        for i, a in enumerate(tracks):
            for b in tracks[i + 1:]:
                edges.setdefault(a, {})
                edges.setdefault(b, {})
                if b not in edges[a]:
                    edges[a][b] = ARTIST_EDGE
                if a not in edges[b]:
                    edges[b][a] = ARTIST_EDGE


def normalise_edges(edges: dict[str, dict[str, float]], k: int) -> dict[str, list[list[object]]]:
    out: dict[str, list[list[object]]] = {}
    for seed, neighbours in edges.items():
        top = sorted(neighbours.items(), key=lambda kv: kv[1], reverse=True)[:k]
        total = sum(v for _, v in top) or 1.0
        out[seed] = [[key, round(value / total, 4)] for key, value in top]
    return out


def build_bundle(rows: list[Row], k: int, version: str) -> dict:
    rows = cap_repeats(rows)
    edges = cooccurrence(rows)
    add_artist_fallback(edges, rows)
    popularity = popularity_scores(rows)
    top_popularity = dict(
        sorted(popularity.items(), key=lambda kv: kv[1], reverse=True)[:20000]
    )
    artist_scores: dict[str, float] = defaultdict(float)
    for key, score in popularity.items():
        artist = artist_of(key)
        if artist:
            artist_scores[artist] += score
    top_artists = dict(sorted(artist_scores.items(), key=lambda kv: kv[1], reverse=True)[:5000])

    return {
        "version": version,
        "generatedAtMs": int(time.time() * 1000),
        "items": normalise_edges(edges, k),
        "popularity": {k2: round(v, 4) for k2, v in top_popularity.items()},
        "artists": {k2: round(v, 4) for k2, v in top_artists.items()},
        "stats": {
            "interactions": len(rows),
            "contributors": len({r.contributor for r in rows}),
            "tracks": len(popularity),
            "seeds": len(edges),
        },
    }


def evaluate(rows: list[Row], k: int) -> dict:
    """Time-split evaluation: train on the first 80%, test on each contributor's later plays."""
    by_contributor: dict[str, list[Row]] = defaultdict(list)
    for row in rows:
        if row.weight > 0:
            by_contributor[row.contributor].append(row)
    train: list[Row] = []
    test: dict[str, set[str]] = {}
    for contributor, items in by_contributor.items():
        items.sort(key=lambda r: r.event_ts)
        if len(items) < 4:
            train.extend(items)
            continue
        cut = max(1, int(len(items) * 0.8))
        train.extend(items[:cut])
        test[contributor] = {r.track_key for r in items[cut:]}

    if len(train) < MIN_INTERACTIONS or len(test) < MIN_CONTRIBUTORS:
        return {"status": "insufficient_data", "train": len(train), "testContributors": len(test)}

    edges = cooccurrence(train)
    add_artist_fallback(edges, train)
    popularity = popularity_scores(train)

    def recs(seed: str) -> list[str]:
        return [key for key, _ in sorted(edges.get(seed, {}).items(), key=lambda kv: kv[1], reverse=True)[:k]]

    def rank_all() -> list[str]:
        return [key for key, _ in sorted(popularity.items(), key=lambda kv: kv[1], reverse=True)[:k]]

    def ndcg(hit_rank: int) -> float:
        return 1.0 / math.log2(hit_rank + 2)

    item_recall = item_ndcg = pop_recall = pop_ndcg = 0.0
    seeds = 0
    for contributor, held in test.items():
        seeds_for_user = [r.track_key for r in train if r.contributor == contributor][-5:]
        if not seeds_for_user or not held:
            continue
        seeds += 1
        item_list: list[str] = []
        for seed in seeds_for_user:
            for key in recs(seed):
                if key not in item_list:
                    item_list.append(key)
        item_list = item_list[:k]
        pop_list = rank_all()
        if held & set(item_list):
            item_recall += 1
            item_ndcg += ndcg(min(item_list.index(x) for x in held & set(item_list)))
        if held & set(pop_list):
            pop_recall += 1
            pop_ndcg += ndcg(min(pop_list.index(x) for x in held & set(pop_list)))

    if seeds == 0:
        return {"status": "insufficient_data", "train": len(train), "testContributors": 0}
    return {
        "status": "ok",
        "k": k,
        "users": seeds,
        "itemItem": {"recall": round(item_recall / seeds, 4), "ndcg": round(item_ndcg / seeds, 4)},
        "popularityBaseline": {"recall": round(pop_recall / seeds, 4), "ndcg": round(pop_ndcg / seeds, 4)},
        "note": "Small samples: treat differences as directional until the corpus grows.",
    }


def selftest() -> int:
    now = int(time.time() * 1000)
    rows: list[Row] = []
    for contributor in range(8):
        for step in range(6):
            key = f"rk:artist{(contributor + step) % 3}::song{step}"
            rows.append(
                Row(
                    contributor=f"c{contributor}",
                    track_key=key,
                    event_ts=now + step * 60_000,
                    weight=1.0 if step != 2 else -0.4,
                    completed=step != 2,
                    artist_key=artist_of(key),
                    title=f"song{step}",
                )
            )
    bundle = build_bundle(rows, TOP_K, "selftest")
    assert bundle["items"], "bundle must contain neighbour edges"
    for neighbours in bundle["items"].values():
        for key, weight in neighbours:
            assert isinstance(key, str) and key.startswith("rk:")
            assert 0 < weight <= 1.0
    assert bundle["popularity"], "popularity map must not be empty"
    assert bundle["stats"]["contributors"] == 8
    payload = json.dumps(bundle)
    assert len(payload) < 8 * 1024 * 1024
    print(f"selftest ok: {bundle['stats']} bytes={len(payload)}")
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default=os.environ.get("LOGA_BASE_URL", ""))
    parser.add_argument("--token", default=os.environ.get("ADMIN_TOKEN", ""))
    parser.add_argument("--since", type=int, default=0)
    parser.add_argument("--until", type=int, default=0)
    parser.add_argument("--k", type=int, default=TOP_K)
    parser.add_argument("--version", default=datetime.now(timezone.utc).strftime("%Y.%m.%d-%H%M"))
    parser.add_argument("--out", default="bundle.json")
    parser.add_argument("--eval", action="store_true")
    parser.add_argument("--selftest", action="store_true")
    args = parser.parse_args(argv)

    if args.selftest:
        return selftest()
    if not args.base_url or not args.token:
        parser.error("--base-url and --token (or LOGA_BASE_URL / ADMIN_TOKEN) are required")

    until = args.until or int(time.time() * 1000)
    rows = fetch_export(args.base_url, args.token, args.since, until)
    if not rows:
        print("no interactions exported; nothing to train", file=sys.stderr)
        return 2

    contributors = len({r.contributor for r in rows})
    if contributors < MIN_CONTRIBUTORS:
        print(f"only {contributors} contributors; bundle will be built but quality claims are off", file=sys.stderr)

    bundle = build_bundle(rows, args.k, args.version)
    if args.eval:
        bundle["evaluation"] = evaluate(cap_repeats(rows), args.k)
    payload = json.dumps(bundle, ensure_ascii=False)
    with open(args.out, "w", encoding="utf-8") as handle:
        handle.write(payload)
    print(json.dumps({"out": args.out, "bytes": len(payload), "stats": bundle["stats"], "evaluation": bundle.get("evaluation")}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))