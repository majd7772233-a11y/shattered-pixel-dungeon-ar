import type { Env } from "../protocol/types";

export type IntegrityOperatorScope = "integrity:inspect" | "integrity:repair";

export interface IntegrityOperatorIdentity {
  subject: string;
  keyId: string;
  tokenId: string;
  scope: IntegrityOperatorScope;
}

interface JwtHeader {
  alg?: string;
  kid?: string;
  typ?: string;
}

interface JwtClaims {
  iss?: string;
  aud?: string | string[];
  sub?: string;
  exp?: number;
  iat?: number;
  nbf?: number;
  jti?: string;
  scope?: string;
}

interface OperatorJwk {
  kty?: string;
  crv?: string;
  kid?: string;
  use?: string;
  alg?: string;
  key_ops?: string[];
  d?: string;
  x?: string;
  y?: string;
  [key: string]: unknown;
}

function decodeBase64Url(value: string): Uint8Array | null {
  if (!/^[A-Za-z0-9_-]+$/.test(value) || value.length % 4 === 1) return null;
  try {
    const padded = value.replace(/-/g, "+").replace(/_/g, "/")
      + "=".repeat((4 - value.length % 4) % 4);
    const decoded = atob(padded);
    return Uint8Array.from(decoded, character => character.charCodeAt(0));
  } catch (_) {
    return null;
  }
}

function decodeJsonPart<T>(value: string): T | null {
  const bytes = decodeBase64Url(value);
  if (!bytes) return null;
  try {
    return JSON.parse(new TextDecoder().decode(bytes)) as T;
  } catch (_) {
    return null;
  }
}

function isExpectedAudience(aud: string | string[] | undefined, expected: string): boolean {
  return typeof aud === "string" ? aud === expected
    : Array.isArray(aud) && aud.includes(expected);
}

function hasScope(scope: string | undefined, required: IntegrityOperatorScope): boolean {
  return typeof scope === "string" && scope.split(/\s+/).includes(required);
}

function readJwks(serialized: string): OperatorJwk[] | null {
  if (serialized.length > 32768) return null;
  try {
    const parsed = JSON.parse(serialized) as { keys?: unknown };
    if (!Array.isArray(parsed.keys) || parsed.keys.length === 0 || parsed.keys.length > 64) return null;
    const keys = parsed.keys as OperatorJwk[];
    const ids = new Set<string>();
    for (const key of keys) {
      if (!key || typeof key.kid !== "string" || key.kid.length < 1 || key.kid.length > 128
          || ids.has(key.kid) || key.kty !== "EC" || key.crv !== "P-256"
          || key.use !== "sig" || key.alg !== "ES256" || key.d !== undefined
          || (Array.isArray(key.key_ops) && !key.key_ops.includes("verify"))) return null;
      ids.add(key.kid);
    }
    return keys;
  } catch (_) {
    return null;
  }
}

export function isIntegrityOperatorAuthConfigured(env: Env): boolean {
  return typeof env.INTEGRITY_OPERATOR_JWKS === "string"
    && env.INTEGRITY_OPERATOR_JWKS.length > 0
    && typeof env.INTEGRITY_OPERATOR_ISSUER === "string"
    && env.INTEGRITY_OPERATOR_ISSUER.length > 0
    && typeof env.INTEGRITY_OPERATOR_AUDIENCE === "string"
    && env.INTEGRITY_OPERATOR_AUDIENCE.length > 0
    && typeof env.INTEGRITY_INTERNAL_HMAC_KEY === "string"
    && new TextEncoder().encode(env.INTEGRITY_INTERNAL_HMAC_KEY).length >= 32;
}

export async function verifyIntegrityOperatorToken(
  token: string,
  env: Env,
  requiredScope: IntegrityOperatorScope,
  nowSeconds = Math.floor(Date.now() / 1000)
): Promise<IntegrityOperatorIdentity | null> {
  if (!isIntegrityOperatorAuthConfigured(env) || token.length > 16384) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  const header = decodeJsonPart<JwtHeader>(parts[0]);
  const claims = decodeJsonPart<JwtClaims>(parts[1]);
  const signature = decodeBase64Url(parts[2]);
  if (!header || !claims || !signature || signature.length !== 64
      || header.alg !== "ES256" || header.typ !== "JWT"
      || typeof header.kid !== "string" || header.kid.length === 0) return null;

  const keys = readJwks(env.INTEGRITY_OPERATOR_JWKS!);
  const jwk = keys?.find(key => key.kid === header.kid);
  if (!jwk) return null;

  if (claims.iss !== env.INTEGRITY_OPERATOR_ISSUER
      || !isExpectedAudience(claims.aud, env.INTEGRITY_OPERATOR_AUDIENCE!)
      || typeof claims.sub !== "string" || claims.sub.trim().length === 0 || claims.sub.length > 128
      || typeof claims.jti !== "string" || claims.jti.length < 16 || claims.jti.length > 256
      || !Number.isSafeInteger(claims.iat) || !Number.isSafeInteger(claims.exp)
      || (claims.nbf !== undefined && !Number.isSafeInteger(claims.nbf))
      || claims.exp! <= nowSeconds || claims.iat! > nowSeconds + 30
      || claims.iat! < nowSeconds - 300 || claims.exp! - claims.iat! > 300
      || (claims.nbf !== undefined && claims.nbf > nowSeconds + 30)
      || !hasScope(claims.scope, requiredScope)) return null;

  try {
    const publicKey = await crypto.subtle.importKey(
      "jwk",
      jwk as JsonWebKey,
      { name: "ECDSA", namedCurve: "P-256" },
      false,
      ["verify"]
    );
    const valid = await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" },
      publicKey,
      toArrayBuffer(signature),
      new TextEncoder().encode(parts[0] + "." + parts[1])
    );
    if (!valid) return null;
  } catch (_) {
    return null;
  }

  return {
    subject: claims.sub,
    keyId: jwk.kid!,
    tokenId: claims.jti!,
    scope: requiredScope
  };
}

function toArrayBuffer(bytes: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return copy.buffer;
}

function encodeBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function sha256(bytes: Uint8Array): Promise<Uint8Array> {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", toArrayBuffer(bytes)));
}

function toHex(bytes: Uint8Array): string {
  return Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
}

function internalSigningInput(
  timestamp: string,
  method: string,
  pathname: string,
  bodyDigest: string
): string {
  return timestamp + "\n" + method.toUpperCase() + "\n" + pathname + "\n" + bodyDigest;
}

export async function signIntegrityInternalRequest(
  secret: string,
  timestamp: string,
  method: string,
  pathname: string,
  body: string
): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const digest = toHex(await sha256(new TextEncoder().encode(body)));
  const signature = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(internalSigningInput(timestamp, method, pathname, digest))
  );
  return encodeBase64Url(new Uint8Array(signature));
}

export async function verifyIntegrityInternalRequest(
  request: Request,
  secret: string | undefined,
  expectedPath: string,
  nowMilliseconds = Date.now()
): Promise<string | null> {
  if (typeof secret !== "string" || new TextEncoder().encode(secret).length < 32
      || request.method !== "POST" || new URL(request.url).pathname !== expectedPath) return null;

  const timestamp = request.headers.get("X-Integrity-Internal-Timestamp") || "";
  const signatureText = request.headers.get("X-Integrity-Internal-Signature") || "";
  if (!/^\d{13}$/.test(timestamp) || Math.abs(nowMilliseconds - Number(timestamp)) > 30000) return null;

  const body = await request.text();
  if (body.length === 0 || new TextEncoder().encode(body).length > 8192) return null;
  const signature = decodeBase64Url(signatureText);
  if (!signature || signature.length !== 32) return null;

  try {
    const key = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["verify"]
    );
    const digest = toHex(await sha256(new TextEncoder().encode(body)));
    const valid = await crypto.subtle.verify(
      "HMAC",
      key,
      toArrayBuffer(signature),
      new TextEncoder().encode(internalSigningInput(timestamp, request.method, expectedPath, digest))
    );
    return valid ? body : null;
  } catch (_) {
    return null;
  }
}
