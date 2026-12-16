# Vibeon API

Express and MongoDB API for song metadata and Backblaze B2 uploads.

## Setup

1. Copy `.env.example` to `.env` and configure MongoDB, B2, and Cloudflare.
2. Make the B2 bucket public and set `MEDIA_BASE_URL` to its public S3-style URL.
3. Configure B2 CORS for your app origins and ensure the public endpoint supports byte-range requests.
4. Run `npm install`, then `npm run dev`. The backend uses the `ffmpeg-static` package to create 64 kbps MP3 playback variants.

Original audio is retained in B2. New uploads also store a 64 kbps MP3 variant; older songs are converted and cached on the first request to `/api/songs/:id/stream/64`. That route supports HTTP byte ranges. Deploy the backend before the Android app can use the 64 kbps URLs returned in `playback64Url`.

## Routes

- `GET /api/songs?q=artist&page=1&limit=20`
- `GET /api/songs/:id`
- `POST /api/auth/login` with admin email and password
- `POST /api/songs` with a bearer token and multipart fields `audio`, `cover`, `title`, `artist`, `album`, `duration`, and `genre`
- `DELETE /api/songs/:id` with a bearer token

The API sets `Accept-Ranges: bytes`, CORS headers, and exposes range-related response headers. The Cloudflare/CDN origin must also support byte-range requests.
