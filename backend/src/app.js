import cors from "cors";
import express from "express";
import helmet from "helmet";
import { createAuthRouter } from "./routes/auth.js";
import { createSongRouter } from "./routes/songs.js";
import { errorHandler, notFoundHandler } from "./middleware/errors.js";

export function createApp({
  songModel,
  storageService,
  authService,
  corsOrigins = [],
  audioTranscoder
}) {
  const app = express();

  app.disable("x-powered-by");
  app.use(helmet({ crossOriginResourcePolicy: { policy: "cross-origin" } }));
  app.use(
    cors({
      origin(origin, callback) {
        if (!origin || corsOrigins.length === 0 || corsOrigins.includes(origin)) {
          callback(null, true);
          return;
        }
        callback(new Error("Origin is not allowed by CORS"));
      },
      methods: ["GET", "HEAD", "POST", "DELETE", "OPTIONS"],
      allowedHeaders: ["Content-Type", "Range", "Authorization"],
      exposedHeaders: [
        "Accept-Ranges",
        "Content-Length",
        "Content-Range",
        "ETag"
      ]
    })
  );
  app.use((req, res, next) => {
    res.setHeader("Accept-Ranges", "bytes");
    res.setHeader("Cross-Origin-Resource-Policy", "cross-origin");
    next();
  });
  app.use(express.json({ limit: "1mb" }));
  app.use("/api/auth", createAuthRouter({ authService }));
  app.use(
    "/api/songs",
    createSongRouter({
      songModel,
      storageService,
      authService,
      audioTranscoder
    })
  );
  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
