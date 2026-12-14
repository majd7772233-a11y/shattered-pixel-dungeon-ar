import { describe, expect, it } from "vitest";
import type { Env } from "../protocol/types";
import {
  isIntegrityOperatorAuthConfigured,
  signIntegrityInternalRequest,
  verifyIntegrityInternalRequest,
  verifyIntegrityOperatorToken
} from "./integrity-operator-auth";

const encoder = new TextEncoder();

function base64Url(value: ArrayBuffer | Uint8Array): string {
  const bytes = value instanceof Uint8Array ? value : new Uint8Array(value);
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function testEnv(jwks: string): Env {
  return {
    MATCH_ROOM: {} as DurableObjectNamespace,
    INTEGRITY_OPERATOR_JWKS: jwks,
    INTEGRITY_OPERATOR_ISSUER: "https://operators.example.test/",
    INTEGRITY_OPERATOR_AUDIENCE: "spd-integrity-ops",
    INTEGRITY_INTERNAL_HMAC_KEY: "test-only-internal-hmac-key-32-bytes-minimum"
  };
}

async function createSignedOperatorToken(
  privateKey: CryptoKey,
  keyId: string,
  nowSeconds: number,
  overrides: Record<string, unknown> = {}
): Promise<string> {
  const header = base64Url(encoder.encode(JSON.stringify({ alg: "ES256", typ: "JWT", kid: keyId })));
  const claims = base64Url(encoder.encode(JSON.stringify({
    iss: "https://operators.example.test/",
    aud: "spd-integrity-ops",
    sub: "operator-alpha",
    iat: nowSeconds,
    nbf: nowSeconds - 5,
    exp: nowSeconds + 120,
    jti: "unique-operator-token-identifier-001",
    scope: "integrity:inspect integrity:repair",
    ...overrides
  })));
  const signingInput = header + "." + claims;
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    privateKey,
    encoder.encode(signingInput)
  );
  return signingInput + "." + base64Url(signature);
}

describe("Integrity Hold operator authentication primitives", () => {
  it("accepts a short-lived ES256 inspect token signed by a configured public key", async () => {
    const pair = await crypto.subtle.generateKey(
      { name: "ECDSA", namedCurve: "P-256" },
      true,
      ["sign", "verify"]
    ) as CryptoKeyPair;
    const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
    Object.assign(jwk, { kid: "operator-key-1", use: "sig", alg: "ES256" });
    const env = testEnv(JSON.stringify({ keys: [jwk] }));
    const now = 1_800_000_000;
    const token = await createSignedOperatorToken(pair.privateKey, "operator-key-1", now);

    expect(isIntegrityOperatorAuthConfigured(env)).toBe(true);
    await expect(verifyIntegrityOperatorToken(token, env, "integrity:inspect", now))
      .resolves.toEqual({
        subject: "operator-alpha",
        keyId: "operator-key-1",
        tokenId: "unique-operator-token-identifier-001",
        scope: "integrity:inspect"
      });
  });

  it("rejects expired, wrong-issuer, wrong-audience, and insufficient-scope tokens", async () => {
    const pair = await crypto.subtle.generateKey(
      { name: "ECDSA", namedCurve: "P-256" },
      true,
      ["sign", "verify"]
    ) as CryptoKeyPair;
    const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
    Object.assign(jwk, { kid: "operator-key-2", use: "sig", alg: "ES256" });
    const env = testEnv(JSON.stringify({ keys: [jwk] }));
    const now = 1_800_000_000;

    const expired = await createSignedOperatorToken(pair.privateKey, "operator-key-2", now, {
      iat: now - 400, exp: now - 1
    });
    const wrongIssuer = await createSignedOperatorToken(pair.privateKey, "operator-key-2", now, {
      iss: "https://untrusted.example.test/"
    });
    const wrongAudience = await createSignedOperatorToken(pair.privateKey, "operator-key-2", now, {
      aud: "another-api"
    });
    const insufficientScope = await createSignedOperatorToken(pair.privateKey, "operator-key-2", now, {
      scope: "integrity:inspect"
    });

    await expect(verifyIntegrityOperatorToken(expired, env, "integrity:inspect", now)).resolves.toBeNull();
    await expect(verifyIntegrityOperatorToken(wrongIssuer, env, "integrity:inspect", now)).resolves.toBeNull();
    await expect(verifyIntegrityOperatorToken(wrongAudience, env, "integrity:inspect", now)).resolves.toBeNull();
    await expect(verifyIntegrityOperatorToken(insufficientScope, env, "integrity:repair", now)).resolves.toBeNull();
  });

  it("rejects tampered signatures and ambiguous JWKS key identifiers", async () => {
    const pair = await crypto.subtle.generateKey(
      { name: "ECDSA", namedCurve: "P-256" },
      true,
      ["sign", "verify"]
    ) as CryptoKeyPair;
    const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
    Object.assign(jwk, { kid: "operator-key-3", use: "sig", alg: "ES256" });
    const env = testEnv(JSON.stringify({ keys: [jwk] }));
    const now = 1_800_000_000;
    const token = await createSignedOperatorToken(pair.privateKey, "operator-key-3", now);
    const parts = token.split(".");
    const tampered = parts[0] + "." + parts[1] + "." + (parts[2][0] === "A" ? "B" : "A") + parts[2].slice(1);
    const duplicateEnv = testEnv(JSON.stringify({ keys: [jwk, jwk] }));

    await expect(verifyIntegrityOperatorToken(tampered, env, "integrity:inspect", now)).resolves.toBeNull();
    await expect(verifyIntegrityOperatorToken(token, duplicateEnv, "integrity:inspect", now)).resolves.toBeNull();
  });

  it("signs and verifies the Worker-to-Durable-Object request envelope", async () => {
    const secret = "test-only-internal-hmac-key-32-bytes-minimum";
    const path = "/__internal/integrity-hold/inspect";
    const timestamp = String(Date.now());
    const body = JSON.stringify({ schemaVersion: 1, operation: "inspect", requestId: "req-1" });
    const signature = await signIntegrityInternalRequest(secret, timestamp, "POST", path, body);
    const request = new Request("https://match-room.internal" + path, {
      method: "POST",
      headers: {
        "X-Integrity-Internal-Timestamp": timestamp,
        "X-Integrity-Internal-Signature": signature
      },
      body
    });

    await expect(verifyIntegrityInternalRequest(request, secret, path)).resolves.toBe(body);
  });

  it("rejects modified bodies, wrong routes, and expired internal signatures", async () => {
    const secret = "test-only-internal-hmac-key-32-bytes-minimum";
    const path = "/__internal/integrity-hold/dry-run";
    const timestamp = String(Date.now());
    const body = JSON.stringify({ schemaVersion: 1, operation: "dry-run" });
    const signature = await signIntegrityInternalRequest(secret, timestamp, "POST", path, body);
    const modified = new Request("https://match-room.internal" + path, {
      method: "POST",
      headers: {
        "X-Integrity-Internal-Timestamp": timestamp,
        "X-Integrity-Internal-Signature": signature
      },
      body: body + " "
    });
    const wrongRoute = new Request("https://match-room.internal/__internal/integrity-hold/inspect", {
      method: "POST",
      headers: {
        "X-Integrity-Internal-Timestamp": timestamp,
        "X-Integrity-Internal-Signature": signature
      },
      body
    });
    const staleTimestamp = String(Date.now() - 60_000);
    const staleSignature = await signIntegrityInternalRequest(secret, staleTimestamp, "POST", path, body);
    const stale = new Request("https://match-room.internal" + path, {
      method: "POST",
      headers: {
        "X-Integrity-Internal-Timestamp": staleTimestamp,
        "X-Integrity-Internal-Signature": staleSignature
      },
      body
    });

    await expect(verifyIntegrityInternalRequest(modified, secret, path)).resolves.toBeNull();
    await expect(verifyIntegrityInternalRequest(wrongRoute, secret, path)).resolves.toBeNull();
    await expect(verifyIntegrityInternalRequest(stale, secret, path)).resolves.toBeNull();
  });

  it("keeps the operator control plane disabled when any mandatory binding is absent", () => {
    const env = testEnv(JSON.stringify({ keys: [] }));
    delete env.INTEGRITY_OPERATOR_AUDIENCE;
    expect(isIntegrityOperatorAuthConfigured(env)).toBe(false);
  });
});
