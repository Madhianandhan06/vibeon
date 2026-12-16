import { transcodeAudioTo64Kbps } from "./audioTranscoder.js";

const MAX_SOURCE_BYTES = 100 * 1024 * 1024;

async function bodyToBuffer(body) {
  if (Buffer.isBuffer(body)) return body;
  if (!body || typeof body[Symbol.asyncIterator] !== "function") {
    throw new Error("Audio object stream is unavailable");
  }

  const chunks = [];
  let totalBytes = 0;
  for await (const chunk of body) {
    const buffer = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    totalBytes += buffer.length;
    if (totalBytes > MAX_SOURCE_BYTES) {
      body.destroy?.();
      throw new Error("Source audio exceeds the size limit");
    }
    chunks.push(buffer);
  }
  return Buffer.concat(chunks, totalBytes);
}

export function createAudioVariantService({
  songModel,
  storageService,
  transcode = transcodeAudioTo64Kbps
}) {
  const inFlight = new Map();

  async function createVariant(song) {
    const source = await storageService.getObject(song.audioKey);
    const sourceBuffer = await bodyToBuffer(source.body);
    const encoded = await transcode(sourceBuffer);
    if (!Buffer.isBuffer(encoded) || encoded.length === 0) {
      throw new Error("64 kbps audio transcoding produced no output");
    }

    const songId = song._id.toString();
    const upload = await storageService.upload("audio-64", {
      originalname: `${songId}.mp3`,
      mimetype: "audio/mpeg",
      size: encoded.length,
      buffer: encoded
    });
    let stored = false;

    try {
      const result = await songModel.updateOne(
        {
          _id: song._id,
          $or: [
            { audio64Key: { $exists: false } },
            { audio64Key: null }
          ]
        },
        { $set: { audio64Key: upload.key } }
      );
      if (result.modifiedCount === 1) {
        stored = true;
        return upload.key;
      }

      const currentSong = await songModel.findById(song._id).lean();
      if (!currentSong?.audio64Key) {
        throw new Error("Unable to save the 64 kbps audio variant");
      }
      return currentSong.audio64Key;
    } finally {
      if (!stored) {
        await storageService.remove([upload.key]).catch((error) => {
          console.error("Failed to clean up duplicate audio variant", error);
        });
      }
    }
  }

  function get64KbpsKey(song) {
    if (song.audio64Key) return Promise.resolve(song.audio64Key);
    if (!song.audioKey) {
      return Promise.reject(new Error("Source audio is not available"));
    }

    const songId = song._id.toString();
    const pending = inFlight.get(songId);
    if (pending) return pending;

    const task = createVariant(song).finally(() => inFlight.delete(songId));
    inFlight.set(songId, task);
    return task;
  }

  return { get64KbpsKey };
}
