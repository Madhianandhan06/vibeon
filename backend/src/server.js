import { createApp } from "./app.js";
import { connectDatabase } from "./config/db.js";
import { getEnvironment } from "./config/env.js";
import { Song } from "./models/Song.js";
import { createAuthService } from "./services/auth.js";
import { createStorageService } from "./services/storage.js";

const environment = getEnvironment();

await connectDatabase(environment.mongoUri);

const app = createApp({
  songModel: Song,
  storageService: createStorageService(environment),
  authService: createAuthService({
    adminEmail: environment.adminEmail,
    adminPassword: environment.adminPassword,
    secret: environment.authSecret
  }),
  corsOrigins: environment.corsOrigins
});

const server = app.listen(environment.port, () => {
  console.log(`Vibeon API listening on port ${environment.port}`);
});

async function shutdown(signal) {
  console.log(`${signal} received; shutting down`);
  server.close(async () => {
    const { disconnectDatabase } = await import("./config/db.js");
    await disconnectDatabase();
    process.exit(0);
  });
}

process.on("SIGTERM", () => shutdown("SIGTERM"));
process.on("SIGINT", () => shutdown("SIGINT"));
