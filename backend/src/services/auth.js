import { createHmac, timingSafeEqual } from "node:crypto";

const TOKEN_TTL_MS = 24 * 60 * 60 * 1000;

function safeEqual(actual, expected) {
  const actualBuffer = Buffer.from(actual);
  const expectedBuffer = Buffer.from(expected);
  return (
    actualBuffer.length === expectedBuffer.length &&
    timingSafeEqual(actualBuffer, expectedBuffer)
  );
}

function sign(value, secret) {
  return createHmac("sha256", secret).update(value).digest("base64url");
}

export function createAuthService({ adminEmail, adminPassword, secret }) {
  function login(email, password) {
    if (
      !safeEqual(email ?? "", adminEmail) ||
      !safeEqual(password ?? "", adminPassword)
    ) {
      return null;
    }

    const expiresAt = Date.now() + TOKEN_TTL_MS;
    const payload = `${encodeURIComponent(adminEmail)}.${expiresAt}`;
    return `${payload}.${sign(payload, secret)}`;
  }

  function verify(token) {
    if (!token) {
      return false;
    }

    const parts = token.split(".");
    if (parts.length !== 3) {
      return false;
    }

    const [email, expiresAtValue, signature] = parts;
    const expiresAt = Number(expiresAtValue);
    const payload = `${email}.${expiresAtValue}`;
    return (
      Number.isFinite(expiresAt) &&
      expiresAt > Date.now() &&
      safeEqual(signature, sign(payload, secret)) &&
      decodeURIComponent(email) === adminEmail
    );
  }

  function requireAdmin(req, res, next) {
    const authorization = req.get("authorization");
    const token = authorization?.startsWith("Bearer ")
      ? authorization.slice(7)
      : null;

    if (!verify(token)) {
      return res.status(401).json({ error: "Admin authentication required" });
    }

    next();
  }

  return { login, requireAdmin };
}
