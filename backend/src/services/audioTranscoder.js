import { spawn } from "node:child_process";
import ffmpegPath from "ffmpeg-static";

const MAX_TRANSCODED_BYTES = 100 * 1024 * 1024;

export function transcodeAudioTo64Kbps(input) {
  if (!Buffer.isBuffer(input) || input.length === 0) {
    return Promise.reject(new Error("Audio input is empty or invalid"));
  }
  if (!ffmpegPath) {
    return Promise.reject(new Error("FFmpeg binary is unavailable"));
  }

  return new Promise((resolve, reject) => {
    const process = spawn(ffmpegPath, [
      "-hide_banner",
      "-loglevel", "error",
      "-i", "pipe:0",
      "-vn",
      "-c:a", "libmp3lame",
      "-b:a", "64k",
      "-ar", "44100",
      "-ac", "2",
      "-f", "mp3",
      "pipe:1"
    ]);
    const chunks = [];
    let outputBytes = 0;
    let stderr = "";
    let settled = false;

    const fail = (error) => {
      if (settled) return;
      settled = true;
      process.kill();
      reject(error);
    };

    process.stdout.on("data", (chunk) => {
      if (settled) return;
      outputBytes += chunk.length;
      if (outputBytes > MAX_TRANSCODED_BYTES) {
        fail(new Error("64 kbps audio output exceeds the size limit"));
        return;
      }
      chunks.push(chunk);
    });
    process.stderr.on("data", (chunk) => {
      stderr += chunk.toString();
    });
    process.stdin.on("error", (error) => {
      if (error.code !== "EPIPE") fail(error);
    });
    process.on("error", (error) => {
      if (settled) return;
      settled = true;
      reject(error);
    });
    process.on("close", (code, signal) => {
      if (settled) return;
      settled = true;
      if (code !== 0) {
        reject(
          new Error(
            stderr.trim() || `FFmpeg exited with code ${code ?? signal}`
          )
        );
        return;
      }
      resolve(Buffer.concat(chunks, outputBytes));
    });

    process.stdin.end(input);
  });
}
