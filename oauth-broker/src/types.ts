export interface Env {
  OAUTH_KV: KVNamespace;
  FIREBASE_PROJECT_ID: string;
  FIRESTORE_DATABASE_ID: string;
  META_GRAPH_VERSION: string;
  APP_CALLBACK_URI: string;
  TIKTOK_AUDITED?: string;
  WORKER_PUBLIC_BASE_URL?: string;
  TOKEN_ENCRYPTION_KEY_BASE64?: string;
  META_APP_ID?: string;
  META_APP_SECRET?: string;
  TIKTOK_CLIENT_KEY?: string;
  TIKTOK_CLIENT_SECRET?: string;
}

export type BrokerPlatform = "facebook" | "instagram" | "tiktok";

export interface ManagedAccount {
  accountId: string;
  label: string;
  accessToken?: string;
  parentPageId?: string;
}

export interface StoredTokenRecord {
  platform: BrokerPlatform;
  uid: string;
  accessToken: string;
  userAccessToken?: string;
  refreshToken?: string;
  expiresAtMs: number;
  accountId: string;
  accountLabel: string;
  grantedScopes: string[];
  availableAccounts?: ManagedAccount[];
}

export interface OAuthStateRecord {
  platform: BrokerPlatform;
  uid: string;
  codeVerifier?: string;
  createdAtMs: number;
}

export interface PublishLogEntry {
  id: string;
  platform: BrokerPlatform;
  action: "publish" | "draft" | "error" | "revoke" | "refresh" | "connect";
  status: "ok" | "error";
  detail: string;
  postId?: string;
  timestampIso: string;
}

export interface CommentSummary {
  id: string;
  author: string;
  text: string;
  createdAt: string;
}

export function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

export function redirectToApp(
  env: Env,
  platform: BrokerPlatform,
  status: "connected" | "error",
  errorMessage?: string,
): Response {
  const base = env.APP_CALLBACK_URI || "lammaai://oauth/callback";
  const url = new URL(base);
  url.searchParams.set("platform", platform.toUpperCase());
  url.searchParams.set("status", status);
  if (errorMessage) {
    const clean = errorMessage.replace(/[\r\n\t]/g, " ").trim().slice(0, 160);
    url.searchParams.set("error", clean);
  }
  return Response.redirect(url.toString(), 302);
}

export function parsePlatform(raw: string): BrokerPlatform | null {
  if (raw === "facebook" || raw === "instagram" || raw === "tiktok") return raw;
  return null;
}

export function tokenKvKey(uid: string, platform: BrokerPlatform): string {
  return `tok:${uid}:${platform}`;
}

export function workerBase(env: Env, reqUrl: URL): string {
  const configured = env.WORKER_PUBLIC_BASE_URL?.trim().replace(/\/+$/, "");
  return configured && configured.startsWith("https://")
    ? configured
    : `https://${reqUrl.host}`;
}

export function validatePublicHttpsMediaUrl(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== "https:") return null;
  if (parsed.username || parsed.password) return null;
  const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, "");
  if (!host || host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
    return null;
  }
  // Reject IPv4 private/loopback/link-local/CGNAT/unspecified literals
  const ipv4 = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (ipv4) {
    const octets = ipv4.slice(1).map((n) => Number(n));
    if (octets.some((o) => o < 0 || o > 255)) return null;
    const [a, b] = octets;
    if (a === 0 || a === 10 || a === 127) return null;
    if (a === 169 && b === 254) return null;
    if (a === 172 && b >= 16 && b <= 31) return null;
    if (a === 192 && b === 168) return null;
    if (a === 100 && b >= 64 && b <= 127) return null;
    if (a >= 224) return null;
  }
  // Reject IPv6 loopback/unspecified/link-local/ULA literals
  if (host.includes(":")) {
    if (host === "::" || host === "::1" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) {
      return null;
    }
    if (host.startsWith("::ffff:")) return null;
  }
  return parsed.toString();
}
