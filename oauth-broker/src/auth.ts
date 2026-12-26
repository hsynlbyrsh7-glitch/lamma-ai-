import { base64UrlToBytes } from "./crypto";
import { Env, jsonResponse } from "./types";

interface JwkCache {
  keys: JsonWebKey[];
  expiresAtMs: number;
}

const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let jwkCache: JwkCache | null = null;

async function fetchGoogleJwks(forceRefresh = false): Promise<JsonWebKey[]> {
  if (!forceRefresh && jwkCache && Date.now() < jwkCache.expiresAtMs) {
    return jwkCache.keys;
  }
  const resp = await fetch(JWKS_URL);
  if (!resp.ok) throw new Error("تعذر جلب مفاتيح التحقق الرسمية من Google.");
  const data = (await resp.json()) as { keys?: JsonWebKey[] };
  if (!Array.isArray(data.keys) || data.keys.length === 0) {
    throw new Error("قائمة مفاتيح Google JWKS فارغة.");
  }
  jwkCache = { keys: data.keys, expiresAtMs: Date.now() + 3600_000 };
  return data.keys;
}

export async function verifyOwnerFirebaseJwt(
  request: Request,
  env: Env,
): Promise<{ uid: string; idToken: string } | Response> {
  const authHeader = request.headers.get("Authorization") || "";
  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!match) {
    return jsonResponse({ error: "يتطلب رمز دخول Firebase صالح." }, 401);
  }
  const idToken = match[1].trim();
  const segments = idToken.split(".");
  if (segments.length !== 3) {
    return jsonResponse({ error: "صيغة رمز الدخول غير صالحة." }, 401);
  }

  let header: { alg?: string; kid?: string };
  let claims: { aud?: string; iss?: string; sub?: string; exp?: number; iat?: number };
  try {
    header = JSON.parse(new TextDecoder().decode(base64UrlToBytes(segments[0])));
    claims = JSON.parse(new TextDecoder().decode(base64UrlToBytes(segments[1])));
  } catch {
    return jsonResponse({ error: "تعذر قراءة بيانات رمز الدخول." }, 401);
  }

  if (header.alg !== "RS256" || !header.kid) {
    return jsonResponse({ error: "خوارزمية توقيع غير مدعومة." }, 401);
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const expectedIss = `https://securetoken.google.com/${env.FIREBASE_PROJECT_ID}`;
  if (
    claims.aud !== env.FIREBASE_PROJECT_ID ||
    claims.iss !== expectedIss ||
    !claims.sub ||
    typeof claims.exp !== "number" ||
    claims.exp <= nowSec ||
    typeof claims.iat !== "number" ||
    claims.iat > nowSec + 60
  ) {
    return jsonResponse({ error: "رمز الدخول منتهي الصلاحية أو غير مطابق للمشروع." }, 401);
  }

  let keys = await fetchGoogleJwks(false);
  let jwk = keys.find((k) => (k as { kid?: string }).kid === header.kid);
  if (!jwk) {
    keys = await fetchGoogleJwks(true);
    jwk = keys.find((k) => (k as { kid?: string }).kid === header.kid);
  }
  if (!jwk) {
    return jsonResponse({ error: "لم يُعثر على مفتاح التوقيع المطابق." }, 401);
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signingInput = new TextEncoder().encode(`${segments[0]}.${segments[1]}`);
  const signature = base64UrlToBytes(segments[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, signingInput);
  if (!valid) {
    return jsonResponse({ error: "توقيع رمز الدخول غير صالح." }, 401);
  }

  const adminDocUrl =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(env.FIREBASE_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(env.FIRESTORE_DATABASE_ID)}` +
    `/documents/admins/${encodeURIComponent(claims.sub)}`;
  const adminResp = await fetch(adminDocUrl, {
    headers: { Authorization: `Bearer ${idToken}` },
  });
  if (!adminResp.ok) {
    return jsonResponse({ error: "هذا الخادم متاح لحساب المالك المعتمد فقط." }, 403);
  }

  return { uid: claims.sub, idToken };
}
