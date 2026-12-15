import assert from "node:assert/strict";
import test from "node:test";
import request from "supertest";
import { createApp } from "../src/app.js";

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
    storageService: { upload: async () => {}, remove: async () => {} }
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
    storageService: { upload: async () => {}, remove: async () => {} }
  });

  const response = await request(app).get("/api/missing");

  assert.equal(response.status, 404);
  assert.equal(response.body.error, "Not found");
});
