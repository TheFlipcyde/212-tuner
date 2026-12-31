# 212 Tuner training intake

Minimal HTTPS ingestion service for the optional **Help improve 212 Tuner** program.

The Android app stays opted out until the user agrees. This service issues upload slots, stores files and JSON metadata, rate-limits by IP and install ID, caps payload size, and deletes everything for an install ID on request.

## Local run

```bash
cd backend
npm install
npm test
npm start
```

Local data uses PGlite in `.pglite/` when `DATABASE_URL` is unset. Do not commit `.pglite/`.

## Secrets

Set these in the host environment. Do not hard-code them.

- `DATABASE_URL` — Postgres on the published host
- `TRAINING_ADMIN_TOKEN` — required for `/v1/export/*`
- `PORT` — provided by the host

## Android endpoint

The Android client endpoint is:

`TRAINING_API_BASE_URL` in `app/build.gradle.kts`

It is set to `https://tuner-training.apps.grok.bot`. Contributions still upload only after the user opts in.

## Export

With the admin token:

- `GET /v1/export/audio` — CSV manifest
- `GET /v1/export/audio.json` — JSON manifest
- `GET /v1/export/coco` — COCO-style keypoints from tap marks
- `GET /v1/export/file/<slotId>` — one WAV or JPEG

## Other hosts

The same Node server runs on any host that can set the environment variables above and provide Postgres. Use HTTPS in front of it. The published Grok Build app should be public so the Android client can upload without a Grok sign-in.
