import assert from "node:assert/strict";
import { PassThrough } from "node:stream";
import test from "node:test";
import request from "supertest";
import { createApp } from "../src/app.js";
import { createAuthService } from "../src/services/auth.js";

const authService = createAuthService({
  adminEmail: "admin@example.com",
  adminPassword: "password",
  secret: "test-secret"
});

function createSongModel(items = []) {
  return {
    find() {
      return {
        sort() {
          return this;
        },
        skip() {
          return this;
        },
        limit() {
          return this;
        },
        async lean() {
          return items;
        }
      };
    },
    async countDocuments() {
      return items.length;
    },
    async create(data) {
      return { _id: "song-id", ...data };
    },
    findById() {
      return {
        async lean() {
          return items[0] ?? null;
        }
      };
    }
  };
}

test("lists songs with pagination and range headers", async () => {
  const app = createApp({
    songModel: createSongModel([{ _id: "1", title: "Test" }]),
    storageService: { upload: async () => {}, remove: async () => {} },
    authService
  });

  const response = await request(app).get("/api/songs?page=1&limit=10");

  assert.equal(response.status, 200);
  assert.equal(response.headers["accept-ranges"], "bytes");
  assert.equal(response.body.pagination.total, 1);
  assert.equal(response.body.items[0].title, "Test");
});

test("returns 404 for an unknown route", async () => {
  const app = createApp({
    songModel: createSongModel(),
    storageService: { upload: async () => {}, remove: async () => {} },
    authService
  });

  const response = await request(app).get("/api/missing");

  assert.equal(response.status, 404);
  assert.equal(response.body.error, "Not found");
});

test("streams a requested byte range", async () => {
  const body = new PassThrough();
  body.end(Buffer.from("range"));
  const app = createApp({
    songModel: {
      ...createSongModel([{ _id: "1", audioKey: "audio/test.mp3" }]),
      findById() {
        return {
          async lean() {
            return { _id: "1", audioKey: "audio/test.mp3" };
          }
        };
      }
    },
    storageService: {
      async getObject(key, range) {
        assert.equal(key, "audio/test.mp3");
        assert.equal(range, "bytes=0-4");
        return {
          body,
          contentLength: 5,
          contentRange: "bytes 0-4/5",
          contentType: "audio/mpeg",
          etag: '"test"'
        };
      },
      upload: async () => {},
      remove: async () => {}
    },
    authService
  });

  const response = await request(app)
    .get("/api/songs/1/stream")
    .set("Range", "bytes=0-4");

  assert.equal(response.status, 206);
  assert.equal(response.headers["content-range"], "bytes 0-4/5");
  assert.equal(response.headers["accept-ranges"], "bytes");
  assert.equal(response.body.toString(), "range");
});

test("protects admin uploads", async () => {
  const app = createApp({
    songModel: createSongModel(),
    storageService: { upload: async () => {}, remove: async () => {} },
    authService
  });

  const response = await request(app).post("/api/songs");

  assert.equal(response.status, 401);
});

test("issues an admin token for valid credentials", async () => {
  const app = createApp({
    songModel: createSongModel(),
    storageService: { upload: async () => {}, remove: async () => {} },
    authService
  });

  const response = await request(app)
    .post("/api/auth/login")
    .send({ email: "admin@example.com", password: "password" });

  assert.equal(response.status, 200);
  assert.equal(typeof response.body.token, "string");
  assert.equal(response.body.expiresIn, 86400);
});
