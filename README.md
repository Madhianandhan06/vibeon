# Vibeon

Android music streaming client and Node.js API.

- `backend/`: Express, MongoDB/Mongoose, Backblaze B2 upload, CDN URLs, search and pagination.
- `app/`: Kotlin, Jetpack Compose, Media3 ExoPlayer, background playback and lock-screen controls.

Set `backend/.env` from `.env.example`, install backend dependencies, and configure `app/build.gradle.kts`'s `API_BASE_URL` with your Render URL. The Android client accepts both direct `audioUrl`/`coverImageUrl` fields and deployed `playbackUrl`/`coverUrl` fields. `MEDIA_BASE_URL` must be a public B2 URL that supports byte-range requests.

The Android player uses direct API streaming, a 60-second forward buffer, and ExoPlayer's built-in next-item preparation. The session service owns playback so it continues after the UI is closed.
