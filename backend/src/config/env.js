import "dotenv/config";

function required(name) {
  const value = process.env[name]?.trim();
  if (!value) {
    throw new Error(`Missing required environment variable: ${name}`);
  }
  return value;
}

export function getEnvironment() {
  const s3Endpoint = required("B2_ENDPOINT");
  const normalizedS3Endpoint = /^https?:\/\//i.test(s3Endpoint)
    ? s3Endpoint
    : `https://${s3Endpoint}`;
  const mediaBaseUrl =
    process.env.MEDIA_BASE_URL?.trim() ||
    process.env.CDN_BASE_URL?.trim();

  if (!mediaBaseUrl) {
    throw new Error("Missing required environment variable: MEDIA_BASE_URL");
  }

  return {
    port: Number(process.env.PORT ?? 3000),
    mongoUri: required("MONGODB_URI"),
    s3Endpoint: normalizedS3Endpoint,
    s3Region: required("B2_REGION"),
    b2KeyId: required("B2_APPLICATION_KEY_ID"),
    b2ApplicationKey: required("B2_APPLICATION_KEY"),
    b2BucketName: required("B2_BUCKET_NAME"),
    adminEmail: required("ADMIN_EMAIL"),
    adminPassword: required("ADMIN_PASSWORD"),
    authSecret: required("AUTH_SECRET"),
    mediaBaseUrl: mediaBaseUrl.replace(/\/$/, ""),
    corsOrigins: (process.env.B2_ALLOWED_ORIGINS ?? "")
      .split(",")
      .map((origin) => origin.trim())
      .filter(Boolean)
  };
}
