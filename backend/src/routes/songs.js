import express from "express";
import multer from "multer";
import { createAudioVariantService } from "../services/audioVariants.js";
import { transcodeAudioTo64Kbps } from "../services/audioTranscoder.js";

const MAX_AUDIO_BYTES = 100 * 1024 * 1024;
const MAX_COVER_BYTES = 10 * 1024 * 1024;

const upload = multer({
  storage: multer.memoryStorage(),
  limits: {
    fileSize: MAX_AUDIO_BYTES,
    files: 2
  },
  fileFilter(req, file, callback) {
    const isAudio = file.fieldname === "audio" && file.mimetype.startsWith("audio/");
    const isCover =
      file.fieldname === "cover" && file.mimetype.startsWith("image/");

    if (!isAudio && !isCover) {
      callback(new multer.MulterError("LIMIT_UNEXPECTED_FILE", file.fieldname));
      return;
    }

    callback(null, true);
  }
});

function parseDuration(value) {
  const duration = Number(value);
  return Number.isFinite(duration) && duration >= 0 ? duration : null;
}

function buildSearchFilter(query) {
  const search = query?.q?.trim();
  const genre = query?.genre?.trim();
  const filter = {};

  if (search) {
    filter.$text = { $search: search };
  }
  if (genre && genre !== "All") {
    filter.genre = genre;
  }

  return filter;
}

function parsePagination(query) {
  const page = Math.max(1, Number.parseInt(query.page ?? "1", 10) || 1);
  const limit = Math.min(
    100,
    Math.max(1, Number.parseInt(query.limit ?? "20", 10) || 20)
  );
  return { page, limit, skip: (page - 1) * limit };
}

function serializeSong(song) {
  const id = song._id.toString();
  return {
    ...song,
    coverUrl: `/api/songs/${id}/cover`,
    playbackUrl: `/api/songs/${id}/stream`,
    playback64Url: `/api/songs/${id}/stream/64`
  };
}

function streamObject(
  songModel,
  storageService,
  keyName,
  contentName,
  resolveKey = (song) => song[keyName]
) {
  return async (req, res, next) => {
    try {
      const song = await songModel.findById(req.params.id).lean();
      if (!song) {
        return res.status(404).json({ error: "Song not found" });
      }

      const key = await resolveKey(song);
      if (!key) {
        return res.status(404).json({ error: `${contentName} not found` });
      }

      const object = await storageService.getObject(key, req.headers.range);
      if (object.contentType) {
        res.setHeader("Content-Type", object.contentType);
      }
      if (object.contentLength !== undefined) {
        res.setHeader("Content-Length", object.contentLength);
      }
      if (object.contentRange) {
        res.setHeader("Content-Range", object.contentRange);
      }
      if (object.etag) {
        res.setHeader("ETag", object.etag);
      }
      res.setHeader(
        "Cache-Control",
        "public, max-age=31536000, immutable, stale-while-revalidate=86400"
      );
      res.status(object.contentRange ? 206 : 200);
      object.body.pipe(res);
    } catch (error) {
      next(error);
    }
  };
}

export function createSongRouter({
  songModel,
  storageService,
  authService,
  audioTranscoder = transcodeAudioTo64Kbps
}) {
  const router = express.Router();
  const audioVariants = createAudioVariantService({
    songModel,
    storageService,
    transcode: audioTranscoder
  });

  router.get("/", async (req, res, next) => {
    try {
      const { page, limit, skip } = parsePagination(req.query);
      const filter = buildSearchFilter(req.query);
      const hasSearch = Boolean(req.query.q?.trim());
      const sort = hasSearch
        ? { score: { $meta: "textScore" }, createdAt: -1 }
        : { createdAt: -1 };
      const projection = hasSearch
        ? { score: { $meta: "textScore" } }
        : {};

      const [items, total] = await Promise.all([
        songModel
          .find(filter, projection)
          .sort(sort)
          .skip(skip)
          .limit(limit)
          .lean(),
        songModel.countDocuments(filter)
      ]);

      res.json({
        items: items.map(serializeSong),
        pagination: {
          page,
          limit,
          total,
          totalPages: Math.ceil(total / limit)
        }
      });
    } catch (error) {
      next(error);
    }
  });

  router.get("/:id", async (req, res, next) => {
    try {
      const song = await songModel.findById(req.params.id).lean();
      if (!song) {
        return res.status(404).json({ error: "Song not found" });
      }
      res.json(serializeSong(song));
    } catch (error) {
      next(error);
    }
  });

  router.get(
    "/:id/stream",
    streamObject(songModel, storageService, "audioKey", "Audio")
  );
  router.get(
    "/:id/stream/64",
    streamObject(
      songModel,
      storageService,
      "audio64Key",
      "64 kbps audio",
      audioVariants.get64KbpsKey
    )
  );
  router.get(
    "/:id/cover",
    streamObject(songModel, storageService, "coverKey", "Cover")
  );

  router.post(
    "/",
    authService.requireAdmin,
    upload.fields([
      { name: "audio", maxCount: 1 },
      { name: "cover", maxCount: 1 }
    ]),
    async (req, res, next) => {
      const audio = req.files?.audio?.[0];
      const cover = req.files?.cover?.[0];
      const duration = parseDuration(req.body.duration);
      const requiredText = ["title", "artist", "album", "genre"];

      if (!audio || !cover) {
        return res.status(400).json({
          error: "Both audio and cover files are required"
        });
      }
      if (cover.size > MAX_COVER_BYTES) {
        return res.status(400).json({
          error: "cover exceeds the 10 MB limit"
        });
      }

      const missingField = requiredText.find(
        (field) => typeof req.body[field] !== "string" || !req.body[field].trim()
      );

      router.delete("/:id", authService.requireAdmin, async (req, res, next) => {
        try {
          const song = await songModel.findById(req.params.id).lean();
          if (!song) {
            return res.status(404).json({ error: "Song not found" });
          }

          await songModel.findByIdAndDelete(req.params.id);
          await storageService.remove(
            [song.audioKey, song.audio64Key, song.coverKey].filter(Boolean)
          );
          res.status(204).end();
        } catch (error) {
          next(error);
        }
      });
      if (missingField || duration === null) {
        return res.status(400).json({
          error: missingField
            ? `${missingField} is required`
            : "duration must be a non-negative number"
        });
      }

      const uploadedKeys = [];
      try {
        const audio64Buffer = await audioTranscoder(audio.buffer);
        const [audioUpload, audio64Upload, coverUpload] = await Promise.all([
          storageService.upload("audio", audio).then((result) => {
            uploadedKeys.push(result.key);
            return result;
          }),
          storageService.upload("audio-64", {
            originalname: "audio-64.mp3",
            mimetype: "audio/mpeg",
            size: audio64Buffer.length,
            buffer: audio64Buffer
          }).then((result) => {
            uploadedKeys.push(result.key);
            return result;
          }),
          storageService.upload("covers", cover).then((result) => {
            uploadedKeys.push(result.key);
            return result;
          })
        ]);

        const song = await songModel.create({
          title: req.body.title.trim(),
          artist: req.body.artist.trim(),
          album: req.body.album.trim(),
          duration,
          genre: req.body.genre.trim(),
          audioUrl: audioUpload.url,
          coverImageUrl: coverUpload.url,
          audioKey: audioUpload.key,
          audio64Key: audio64Upload.key,
          coverKey: coverUpload.key,
          mimeType: audio.mimetype,
          size: audio.size
        });

        res.status(201).json(serializeSong(song.toObject()));
      } catch (error) {
        if (uploadedKeys.length > 0) {
          await storageService.remove(uploadedKeys).catch((cleanupError) => {
            console.error("Failed to clean up uploaded objects", cleanupError);
          });
        }
        next(error);
      }
    }
  );

  return router;
}
