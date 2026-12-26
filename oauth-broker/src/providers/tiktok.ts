import { encryptJson, randomToken, sha256Base64Url } from "../crypto";
import { appendLog } from "../logs";
import {
  Env,
  jsonResponse,
  OAuthStateRecord,
  redirectToApp,
  StoredTokenRecord,
  tokenKvKey,
  validatePublicHttpsMediaUrl,
  workerBase,
} from "../types";

export async function initTikTokOAuth(
  env: Env,
  reqUrl: URL,
  uid: string,
  state: string,
): Promise<Response> {
  if (!env.TIKTOK_CLIENT_KEY || !env.TIKTOK_CLIENT_SECRET) {
    return jsonResponse({ error: "لم يُضف TIKTOK_CLIENT_KEY أو TIKTOK_CLIENT_SECRET بعد." }, 503);
  }
  const codeVerifier = randomToken(32);
  const codeChallenge = await sha256Base64Url(codeVerifier);
  const redirectUri = `${workerBase(env, reqUrl)}/auth/tiktok/callback`;
  const stateRec: OAuthStateRecord = {
    platform: "tiktok",
    uid,
    codeVerifier,
    createdAtMs: Date.now(),
  };
  await env.OAUTH_KV.put(`state:${state}`, await encryptJson(env, stateRec), {
    expirationTtl: 600,
  });
  const authUrl = new URL("https://www.tiktok.com/v2/auth/authorize/");
  authUrl.searchParams.set("client_key", env.TIKTOK_CLIENT_KEY);
  authUrl.searchParams.set("scope", "user.info.basic,video.upload,video.publish");
  authUrl.searchParams.set("response_type", "code");
  authUrl.searchParams.set("redirect_uri", redirectUri);
  authUrl.searchParams.set("state", state);
  authUrl.searchParams.set("code_challenge", codeChallenge);
  authUrl.searchParams.set("code_challenge_method", "S256");
  return jsonResponse({ authorizeUrl: authUrl.toString() });
}

async function fetchTikTokDisplayName(accessToken: string): Promise<string> {
  try {
    const r = await fetch(
      "https://open.tiktokapis.com/v2/user/info/?fields=display_name,username",
      { headers: { Authorization: `Bearer ${accessToken}` } },
    );
    const data = (await r.json()) as {
      data?: { user?: { display_name?: string; username?: string } };
    };
    const u = data.data?.user;
    if (u?.display_name) return u.display_name;
    if (u?.username) return `@${u.username}`;
  } catch {
    // Non-fatal fallback
  }
  return "TikTok Account";
}

export async function handleTikTokCallback(
  env: Env,
  reqUrl: URL,
  stateRec: OAuthStateRecord,
  code: string,
): Promise<Response> {
  if (!env.TIKTOK_CLIENT_KEY || !env.TIKTOK_CLIENT_SECRET || !stateRec.codeVerifier) {
    return redirectToApp(env, "tiktok", "error", "tiktok_not_configured");
  }
  const redirectUri = `${workerBase(env, reqUrl)}/auth/tiktok/callback`;
  const body = new URLSearchParams({
    client_key: env.TIKTOK_CLIENT_KEY,
    client_secret: env.TIKTOK_CLIENT_SECRET,
    code,
    grant_type: "authorization_code",
    redirect_uri: redirectUri,
    code_verifier: stateRec.codeVerifier,
  });
  const tokenResp = await fetch("https://open.tiktokapis.com/v2/oauth/token/", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: body.toString(),
  });
  const tokenData = (await tokenResp.json()) as {
    access_token?: string;
    refresh_token?: string;
    expires_in?: number;
    open_id?: string;
    scope?: string;
    error_description?: string;
  };
  if (!tokenResp.ok || !tokenData.access_token) {
    await appendLog(env, stateRec.uid, {
      platform: "tiktok",
      action: "error",
      status: "error",
      detail: tokenData.error_description || "tiktok_token_error",
    });
    return redirectToApp(env, "tiktok", "error", tokenData.error_description || "tiktok_token_error");
  }
  const displayName = await fetchTikTokDisplayName(tokenData.access_token);
  const stored: StoredTokenRecord = {
    platform: "tiktok",
    uid: stateRec.uid,
    accessToken: tokenData.access_token,
    refreshToken: tokenData.refresh_token,
    expiresAtMs: Date.now() + (tokenData.expires_in ?? 86400) * 1000,
    accountId: tokenData.open_id || "",
    accountLabel: displayName,
    grantedScopes: (tokenData.scope || "").split(",").map((s) => s.trim()).filter(Boolean),
  };
  await env.OAUTH_KV.put(tokenKvKey(stateRec.uid, "tiktok"), await encryptJson(env, stored));
  await appendLog(env, stateRec.uid, {
    platform: "tiktok",
    action: "connect",
    status: "ok",
    detail: `تم ربط حساب TikTok: ${displayName}`,
  });
  return redirectToApp(env, "tiktok", "connected");
}

/**
 * Automatically rotates TikTok access_token using refresh_token when within
 * 5 minutes of expiry so sessions stay reliable without re-login.
 */
export async function ensureFreshTikTokToken(
  env: Env,
  uid: string,
  rec: StoredTokenRecord,
): Promise<StoredTokenRecord> {
  const needsRefresh = Date.now() >= rec.expiresAtMs - 5 * 60 * 1000;
  if (!needsRefresh || !rec.refreshToken || !env.TIKTOK_CLIENT_KEY || !env.TIKTOK_CLIENT_SECRET) {
    return rec;
  }
  const body = new URLSearchParams({
    client_key: env.TIKTOK_CLIENT_KEY,
    client_secret: env.TIKTOK_CLIENT_SECRET,
    grant_type: "refresh_token",
    refresh_token: rec.refreshToken,
  });
  const resp = await fetch("https://open.tiktokapis.com/v2/oauth/token/", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: body.toString(),
  });
  const data = (await resp.json()) as {
    access_token?: string;
    refresh_token?: string;
    expires_in?: number;
    scope?: string;
  };
  if (!resp.ok || !data.access_token) {
    await appendLog(env, uid, {
      platform: "tiktok",
      action: "error",
      status: "error",
      detail: "تعذر تجديد رمز TikTok تلقائياً؛ يرجى إعادة التفويض.",
    });
    return rec;
  }
  const updated: StoredTokenRecord = {
    ...rec,
    accessToken: data.access_token,
    refreshToken: data.refresh_token || rec.refreshToken,
    expiresAtMs: Date.now() + (data.expires_in ?? 86400) * 1000,
    grantedScopes: data.scope
      ? data.scope.split(",").map((s) => s.trim()).filter(Boolean)
      : rec.grantedScopes,
  };
  await env.OAUTH_KV.put(tokenKvKey(uid, "tiktok"), await encryptJson(env, updated));
  await appendLog(env, uid, {
    platform: "tiktok",
    action: "refresh",
    status: "ok",
    detail: "تم تجديد رمز وصول TikTok تلقائياً.",
  });
  return updated;
}

export async function getTikTokInsights(
  env: Env,
  uid: string,
  rawRec: StoredTokenRecord,
): Promise<Response> {
  const rec = await ensureFreshTikTokToken(env, uid, rawRec);
  const r = await fetch(
    "https://open.tiktokapis.com/v2/user/info/?fields=display_name,follower_count,likes_count,video_count",
    { headers: { Authorization: `Bearer ${rec.accessToken}` } },
  );
  const data = (await r.json()) as {
    data?: { user?: { display_name?: string; follower_count?: number; likes_count?: number; video_count?: number } };
    error?: { message?: string };
  };
  if (!r.ok) return jsonResponse({ error: data.error?.message || "تعذر جلب إحصائيات TikTok." }, 502);
  const u = data.data?.user;
  return jsonResponse({
    summary: `إحصائيات TikTok (${u?.display_name || rec.accountLabel})`,
    metrics: {
      "المتابعون": String(u?.follower_count ?? 0),
      "الإعجابات": String(u?.likes_count ?? 0),
      "الفيديوهات": String(u?.video_count ?? 0),
    },
  });
}

export async function publishTikTok(
  env: Env,
  uid: string,
  rawRec: StoredTokenRecord,
  payload: { caption?: string; title?: string; mediaUrl?: string; mediaKind?: string; privacyLevel?: string },
): Promise<Response> {
  const rec = await ensureFreshTikTokToken(env, uid, rawRec);
  const safeMediaUrl = validatePublicHttpsMediaUrl((payload.mediaUrl || "").trim());
  if (!safeMediaUrl) {
    return jsonResponse({ error: "TikTok يتطلب رابط فيديو HTTPS عام وآمن." }, 400);
  }
  const isDraft = (payload.mediaKind || "").toLowerCase() === "draft";
  const endpoint = isDraft
    ? "https://open.tiktokapis.com/v2/post/publish/inbox/video/init/"
    : "https://open.tiktokapis.com/v2/post/publish/video/init/";
  const allowedPrivacy = new Set([
    "PUBLIC_TO_EVERYONE",
    "MUTUAL_FOLLOW_FRIENDS",
    "FOLLOWER_OF_CREATOR",
    "SELF_ONLY",
  ]);
  const requestedPrivacy = (payload.privacyLevel || "").trim().toUpperCase();
  const privacy = env.TIKTOK_AUDITED === "true" && allowedPrivacy.has(requestedPrivacy)
    ? requestedPrivacy
    : "SELF_ONLY";

  const body = isDraft
    ? { source_info: { source: "PULL_FROM_URL", video_url: safeMediaUrl } }
    : {
        post_info: {
          title: (payload.title || payload.caption || "").slice(0, 150),
          privacy_level: privacy,
        },
        source_info: { source: "PULL_FROM_URL", video_url: safeMediaUrl },
      };

  const r = await fetch(endpoint, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${rec.accessToken}`,
      "Content-Type": "application/json; charset=UTF-8",
    },
    body: JSON.stringify(body),
  });
  const data = (await r.json()) as {
    data?: { publish_id?: string };
    error?: { message?: string };
  };
  if (!r.ok) {
    const msg = data.error?.message || "فشل إرسال فيديو TikTok.";
    await appendLog(env, uid, { platform: "tiktok", action: "error", status: "error", detail: msg });
    return jsonResponse({ error: msg }, 502);
  }
  const postId = data.data?.publish_id || "";
  const statusText = isDraft
    ? "تم إرسال الفيديو إلى مسودات TikTok (Inbox)."
    : `تم إرسال فيديو TikTok بخصوصية ${privacy}.`;
  await appendLog(env, uid, {
    platform: "tiktok",
    action: isDraft ? "draft" : "publish",
    status: "ok",
    postId,
    detail: statusText,
  });
  return jsonResponse({ postId, status: statusText });
}

export async function revokeTikTok(env: Env, rec: StoredTokenRecord): Promise<boolean> {
  if (!env.TIKTOK_CLIENT_KEY || !env.TIKTOK_CLIENT_SECRET) return false;
  const form = new URLSearchParams({
    client_key: env.TIKTOK_CLIENT_KEY,
    client_secret: env.TIKTOK_CLIENT_SECRET,
    token: rec.accessToken,
  });
  try {
    const r = await fetch("https://open.tiktokapis.com/v2/oauth/revoke/", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: form.toString(),
    });
    return r.ok;
  } catch {
    return false;
  }
}
