# Vibeon API

Express and MongoDB API for song metadata and Backblaze B2 uploads.

## Setup

1. Copy `.env.example` to `.env` and configure MongoDB, B2, and Cloudflare.
2. Make the B2 bucket public and set `MEDIA_BASE_URL` to its public S3-style URL.
3. Configure B2 CORS for your app origins and ensure the public endpoint supports byte-range requests.
4. Run `npm install`, then `npm run dev`.

The API does not proxy audio bytes. It stores B2 object keys and returns public B2 URLs, letting Media3 request byte ranges directly.

## Routes

- `GET /api/songs?q=artist&page=1&limit=20`
- `GET /api/songs/:id`
- `POST /api/auth/login` with admin email and password
- `POST /api/songs` with a bearer token and multipart fields `audio`, `cover`, `title`, `artist`, `album`, `duration`, and `genre`
- `DELETE /api/songs/:id` with a bearer token

The API sets `Accept-Ranges: bytes`, CORS headers, and exposes range-related response headers. The Cloudflare/CDN origin must also support byte-range requests.
