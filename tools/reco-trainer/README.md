# Collective recommendation trainer

Offline tooling for the collective slice of LogaRhythm's recommender. It runs on the developer
machine, never on a device and never inside the Cloudflare Worker.

`train.py` reads the admin export of anonymous interactions, caps repeats per listener, builds an
item–item co-occurrence table with shrinkage plus an artist fallback, and writes a versioned JSON
bundle (`items`, `popularity`, `artists`). `--eval` adds a time-split `Recall@K` / `NDCG@K` report
against a popularity baseline.

`publish.py` uploads that bundle to `/admin/reco/publish`. Training and publishing are separate.

Python 3.9+, standard library only.

```bash
python train.py --selftest
python train.py --base-url <worker-url> --token "$ADMIN_TOKEN" --out bundle.json --eval
python publish.py --base-url <worker-url> --token "$ADMIN_TOKEN" --bundle bundle.json
```