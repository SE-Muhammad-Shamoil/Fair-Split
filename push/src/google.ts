// Talking to Google with only Web Crypto and fetch (no SDKs): verify a Firebase ID token, get an
// access token for the service account, read Firestore documents and send FCM messages.

const b64urlToBytes = (s: string): Uint8Array => {
  const b = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4));
  return Uint8Array.from(b, (c) => c.charCodeAt(0));
};
const bytesToB64url = (b: Uint8Array): string =>
  btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const enc = new TextEncoder();
const RS256 = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" } as const;

// ---------- Firebase ID tokens ----------

export interface Jwk { kid: string; kty: string; n: string; e: string; alg?: string }
export type KeyFetcher = () => Promise<Jwk[]>;

const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let jwksCache: { keys: Jwk[]; until: number } | null = null;

/** Google's public keys for Firebase ID tokens, cached as long as Google says. */
export const googleKeys: KeyFetcher = async () => {
  if (jwksCache && jwksCache.until > Date.now()) return jwksCache.keys;
  const r = await fetch(JWKS_URL);
  if (!r.ok) throw new Error("jwks");
  const keys = ((await r.json()) as { keys: Jwk[] }).keys;
  const maxAge = Number(/max-age=(\d+)/.exec(r.headers.get("cache-control") ?? "")?.[1] ?? 3600);
  jwksCache = { keys, until: Date.now() + Math.min(maxAge, 86400) * 1000 };
  return keys;
};

/**
 * Checks a Firebase ID token the way the Admin SDK does: RS256 signature by one of Google's
 * current keys, right project (aud and iss), not expired, issued in the past, and a user id.
 * Returns the uid, or null for anything wrong.
 */
export async function verifyIdToken(token: string, projectId: string, keys: KeyFetcher, now = Date.now()): Promise<string | null> {
  try {
    const parts = token.split(".");
    if (parts.length !== 3 || token.length > 4096) return null;
    const header = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[0])));
    const p = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[1])));
    if (header.alg !== "RS256" || typeof header.kid !== "string") return null;
    const jwk = (await keys()).find((k) => k.kid === header.kid);
    if (!jwk) return null;
    const key = await crypto.subtle.importKey("jwk", { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", ext: true }, RS256, false, ["verify"]);
    const ok = await crypto.subtle.verify(RS256, key, b64urlToBytes(parts[2]), enc.encode(`${parts[0]}.${parts[1]}`));
    if (!ok) return null;
    const t = Math.floor(now / 1000);
    if (p.aud !== projectId || p.iss !== `https://securetoken.google.com/${projectId}`) return null;
    if (typeof p.exp !== "number" || p.exp <= t) return null;
    if (typeof p.iat !== "number" || p.iat > t + 300) return null;
    if (typeof p.auth_time !== "number" || p.auth_time > t + 300) return null;
    if (typeof p.sub !== "string" || p.sub.length === 0 || p.sub.length > 128) return null;
    return p.sub;
  } catch {
    return null;
  }
}

// ---------- service account access token ----------

export interface ServiceAccount { client_email: string; private_key: string; project_id?: string }

let accessCache: { token: string; until: number } | null = null;
const SCOPES = "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging";

/** A signed JWT (RS256) from the service account's private key. */
export async function signJwt(sa: ServiceAccount, claims: Record<string, unknown>): Promise<string> {
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const key = await crypto.subtle.importKey("pkcs8", b64urlToBytes(pem.replace(/\+/g, "-").replace(/\//g, "_")), RS256, false, ["sign"]);
  const head = bytesToB64url(enc.encode(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const body = bytesToB64url(enc.encode(JSON.stringify(claims)));
  const sig = new Uint8Array(await crypto.subtle.sign(RS256, key, enc.encode(`${head}.${body}`)));
  return `${head}.${body}.${bytesToB64url(sig)}`;
}

export async function accessToken(sa: ServiceAccount): Promise<string> {
  if (accessCache && accessCache.until > Date.now()) return accessCache.token;
  const iat = Math.floor(Date.now() / 1000);
  const assertion = await signJwt(sa, {
    iss: sa.client_email, scope: SCOPES, aud: "https://oauth2.googleapis.com/token", iat, exp: iat + 3600,
  });
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${assertion}`,
  });
  if (!r.ok) throw new Error(`oauth ${r.status}`);
  const j = (await r.json()) as { access_token: string; expires_in: number };
  accessCache = { token: j.access_token, until: Date.now() + (j.expires_in - 120) * 1000 };
  return j.access_token;
}

// ---------- Firestore (REST, read only) ----------

type Value = Record<string, unknown>;

/** Firestore's typed JSON ({stringValue: "x"}, {mapValue: {fields}} ...) to plain values. */
export function decode(v: Value): unknown {
  if ("stringValue" in v) return v.stringValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("booleanValue" in v) return v.booleanValue;
  if ("nullValue" in v) return null;
  if ("timestampValue" in v) return Date.parse(String(v.timestampValue));
  if ("arrayValue" in v) return (((v.arrayValue as Value).values as Value[]) ?? []).map(decode);
  if ("mapValue" in v) return decodeFields(((v.mapValue as Value).fields as Record<string, Value>) ?? {});
  return null;
}
export function decodeFields(f: Record<string, Value>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(f)) out[k] = decode(v);
  return out;
}

export class Firestore {
  private projectId: string;
  private token: () => Promise<string>;
  constructor(projectId: string, token: () => Promise<string>) {
    this.projectId = projectId;
    this.token = token;
  }
  private get root() { return `projects/${this.projectId}/databases/(default)/documents`; }

  async get(path: string): Promise<Record<string, unknown> | null> {
    const r = await fetch(`https://firestore.googleapis.com/v1/${this.root}/${path}`, {
      headers: { authorization: `Bearer ${await this.token()}` },
    });
    if (r.status === 404) return null;
    if (!r.ok) throw new Error(`firestore ${r.status}`);
    return decodeFields(((await r.json()) as { fields?: Record<string, Value> }).fields ?? {});
  }

  /** Several documents in one request, keyed by path (missing ones are left out). */
  async getAll(paths: string[]): Promise<Map<string, Record<string, unknown>>> {
    const out = new Map<string, Record<string, unknown>>();
    if (paths.length === 0) return out;
    const r = await fetch(`https://firestore.googleapis.com/v1/${this.root}:batchGet`, {
      method: "POST",
      headers: { authorization: `Bearer ${await this.token()}`, "content-type": "application/json" },
      body: JSON.stringify({ documents: paths.map((p) => `${this.root}/${p}`) }),
    });
    if (!r.ok) throw new Error(`firestore ${r.status}`);
    for (const item of (await r.json()) as { found?: { name: string; fields?: Record<string, Value> } }[]) {
      if (item.found) out.set(item.found.name.slice(this.root.length + 1), decodeFields(item.found.fields ?? {}));
    }
    return out;
  }
}

// ---------- FCM ----------

/** Sends one notification to one device. Returns false for a dead or invalid token. */
export async function sendFcm(projectId: string, token: string, msg: { title: string; body: string; tag: string; data: Record<string, string> }, bearer: string): Promise<boolean> {
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
    method: "POST",
    headers: { authorization: `Bearer ${bearer}`, "content-type": "application/json" },
    body: JSON.stringify({
      message: {
        token,
        notification: { title: msg.title, body: msg.body },
        android: { priority: "high", notification: { channel_id: "activity", tag: msg.tag.slice(0, 120) } },
        data: msg.data,
      },
    }),
  });
  return r.ok;
}
