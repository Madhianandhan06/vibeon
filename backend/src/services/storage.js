import {
  DeleteObjectCommand,
  GetObjectCommand,
  PutObjectCommand,
  S3Client
} from "@aws-sdk/client-s3";
import { randomUUID } from "node:crypto";
import path from "node:path";

function safeExtension(fileName) {
  const extension = path.extname(fileName).toLowerCase();
  return /^[a-z0-9]{1,10}$/.test(extension.slice(1))
    ? extension
    : "";
}

export function createStorageService(config) {
  const client = new S3Client({
    endpoint: config.s3Endpoint,
    region: config.s3Region,
    credentials: {
      accessKeyId: config.b2KeyId,
      secretAccessKey: config.b2ApplicationKey
    },
    forcePathStyle: true
  });

  async function upload(kind, file) {
    const key = `${kind}/${randomUUID()}${safeExtension(file.originalname)}`;
    await client.send(
      new PutObjectCommand({
        Bucket: config.b2BucketName,
        Key: key,
        Body: file.buffer,
        ContentType: file.mimetype,
        ContentLength: file.size,
        CacheControl: "public, max-age=31536000, immutable"
      })
    );

    return {
      key,
      url: `${config.mediaBaseUrl}/${encodeURI(key)}`
    };
  }

  async function remove(keys) {
    await Promise.all(
      keys.map((Key) =>
        client.send(
          new DeleteObjectCommand({
            Bucket: config.b2BucketName,
            Key
          })
        )
      )
    );
  }

  async function getObject(key, range) {
    const response = await client.send(
      new GetObjectCommand({
        Bucket: config.b2BucketName,
        Key: key,
        Range: range
      })
    );

    return {
      body: response.Body,
      contentLength: response.ContentLength,
      contentRange: response.ContentRange,
      contentType: response.ContentType,
      etag: response.ETag
    };
  }

  return { upload, getObject, remove };
}
