# TikRec — TikTok Live Recorder

Record TikTok live streams by username. Multiple streams at the same time, native MP4 output saved to shared storage (`Movies/TikRec`).

## Features

- **Record by username** — paste `@username`, TikRec finds the live room and the stream URL automatically.
- **Many concurrent recordings** — each stream runs its own independent engine; start/stop any of them at any time.
- **Per-session controls** — every recording card has a **REC** and **STOP** button plus a live `HH:MM:SS` counter, file size, room ID and status (FINDING / LIVE / SAVING / SAVED / ERROR).
- **MP4 output in shared storage** — recordings land in `Movies/TikRec` via MediaStore (visible in any gallery/file app). Uses fragmented MP4 so even an interrupted recording stays playable.
- **Cool dark UI** — Jetpack Compose, neon gradient theme, pulsing LIVE indicator.
- **Works in background** — a foreground service keeps recording when the screen is off or the app is in the background.

## How it works

1. The resolver fetches the TikTok live page for the username, extracts the `roomId`, then queries TikTok's live detail API to get the signed stream URL (FLV/HLS).
2. An embedded FFmpeg engine (`ffmpeg-kit`) remuxes the stream with stream-copy (`-c copy`) directly into MP4 — no re-encoding, very light on the CPU, which is what makes many parallel recordings feasible.
3. While recording, the file is held in app cache; on stop it is copied into `Movies/TikRec` through MediaStore.

## Build locally

Open in Android Studio (Koala+) and run, or:

```bash
gradle :app:assembleDebug   # or ./gradlew once the wrapper is generated
```

## GitHub Actions

`.github/workflows/build-apk.yml` builds the APK on every push to `main` (and on manual dispatch), uploads it as a workflow artifact, and publishes it as a GitHub Release (`softprops/action-gh-release`) using the built-in `GITHUB_TOKEN`.

## Push to GitHub

```bash
git init -b main
git add -A
git commit -m "Initial commit: TikRec — TikTok live recorder"

# Option A — GitHub CLI (creates the repo and pushes in one step):
gh repo create ateftikrec/tiktok-live-recorder --public --source=. --remote=origin --push

# Option B — create an empty repo named "tiktok-live-recorder" at https://github.com/new first, then:
git remote add origin git@github.com:ateftikrec/tiktok-live-recorder.git
git push -u origin main
```

## Disclaimer

Record only content you own or are authorized to record. Respect TikTok's Terms of Service, broadcaster rights and local laws. This tool is provided for personal/archival use.
