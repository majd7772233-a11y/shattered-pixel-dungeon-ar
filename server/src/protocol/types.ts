export interface Env {
  MATCH_ROOM: DurableObjectNamespace;
  /** Public ES256 JWKS used only by the private Integrity Hold operator plane. */
  INTEGRITY_OPERATOR_JWKS?: string;
  INTEGRITY_OPERATOR_ISSUER?: string;
  INTEGRITY_OPERATOR_AUDIENCE?: string;
  /** Shared Worker-to-Durable-Object MAC key; configure as a Cloudflare secret. */
  INTEGRITY_INTERNAL_HMAC_KEY?: string;
}

export interface NetworkMessage {
  protocolVersion: string;
  messageType: string;
  requestId?: string;
  sequence?: number;
  senderId?: string;
  payloadJson: string;
}

export interface SessionData {
  playerId: string;
  /** Current token persisted for this exact player/socket generation. */
  sessionToken: string;
}

/** Assign stable room identities while keeping local SPD Actor.id() as a runtime-only key. */
