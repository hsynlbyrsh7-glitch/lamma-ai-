import { encryptJson } from "../crypto";
import { appendLog } from "../logs";
import {
  CommentSummary,
  Env,
  jsonResponse,
  ManagedAccount,
  OAuthStateRecord,
  redirectToApp,
  StoredTokenRecord,
  tokenKvKey,
  validatePublicHttpsMediaUrl,
  workerBase,
} from "../types";

export async function initMetaOAuth(
  env: Env,
  reqUrl: URL,
  uid: string,
  platform: "facebook" | "instagram",
  state: string,
): Promise<Response> {
  if (!env.META_APP_ID || !env.META_APP_SECRET) {
    return jsonResponse({ error: "لم يُضف META_APP_ID أو META_APP_SECRET بعد." }, 503);
  }
  const scopes =
    platform === "facebook"
      ? "pages_show_list,pages_read_engagement,pages_manage_posts"
      : "instagram_basic,instagram_content_publish,pages_show_list,pages_read_engagement";
  const redirectUri = `${workerBase(env, reqUrl)}/auth/${platform}/callback`;
  const stateRec: OAuthStateRecord = { platform, uid, createdAtMs: Date.now() };
  await env.OAUTH_KV.put(`state:${state}`, await encryptJson(env, stateRec), {
    expirationTtl: 600,
  });
  const authUrl = new URL(`https://www.facebook.com/${env.META_GRAPH_VERSION}/dialog/oauth`);
  authUrl.searchParams.set("client_id", env.META_APP_ID);
  authUrl.searchParams.set("redirect_uri", redirectUri);
  authUrl.searchParams.set("state", state);
  authUrl.searchParams.set("scope", scopes);
  authUrl.searchParams.set("response_type", "code");
  return jsonResponse({ authorizeUrl: authUrl.toString() });
}

export async function handleMetaCallback(
  env: Env,
  reqUrl: URL,
  stateRec: OAuthStateRecord,
  platform: "facebook" | "instagram",
  code: string,
): Promise<Response> {
  if (!env.META_APP_ID || !env.META_APP_SECRET) {
    return redirectToApp(env, platform, "error", "meta_not_configured");
  }
  const redirectUri = `${workerBase(env, reqUrl)}/auth/${platform}/callback`;
  const tokenUrl = new URL(`https://graph.facebook.com/${env.META_GRAPH_VERSION}/oauth/access_token`);
  tokenUrl.searchParams.set("client_id", env.META_APP_ID);
  tokenUrl.searchParams.set("client_secret", env.META_APP_SECRET);
  tokenUrl.searchParams.set("redirect_uri", redirectUri);
  tokenUrl.searchParams.set("code", code);

  const tokenResp = await fetch(tokenUrl.toString());
  const tokenData = (await tokenResp.json()) as {
    access_token?: string;
    expires_in?: number;
    error?: { message?: string };
  };
  if (!tokenResp.ok || !tokenData.access_token) {
    await appendLog(env, stateRec.uid, {
      platform,
      action: "error",
      status: "error",
      detail: tokenData.error?.message || "meta_token_error",
    });
    return redirectToApp(env, platform, "error", tokenData.error?.message || "meta_token_error");
  }

  const meResp = await fetch(
    `https://graph.facebook.com/${env.META_GRAPH_VERSION}/me/accounts?fields=id,name,access_token,instagram_business_account{id,username}&access_token=${encodeURIComponent(tokenData.access_token)}`,
  );
  const meData = (await meResp.json()) as {
    data?: Array<{
      id: string;
      name: string;
      access_token?: string;
      instagram_business_account?: { id: string; username?: string };
    }>;
    error?: { message?: string };
  };
  if (!meResp.ok) {
    const msg = meData.error?.message || "meta_accounts_fetch_failed";
    await appendLog(env, stateRec.uid, { platform, action: "error", status: "error", detail: msg });
    return redirectToApp(env, platform, "error", msg);
  }
  const pages = meData.data ?? [];
  const availableAccounts: ManagedAccount[] = [];

  for (const p of pages) {
    if (platform === "facebook") {
      availableAccounts.push({
        accountId: p.id,
        label: p.name,
        accessToken: p.access_token || tokenData.access_token,
      });
    } else if (p.instagram_business_account?.id) {
      availableAccounts.push({
        accountId: p.instagram_business_account.id,
        label: p.instagram_business_account.username
          ? `@${p.instagram_business_account.username} (${p.name})`
          : `${p.name} (IG)`,
        accessToken: p.access_token || tokenData.access_token,
        parentPageId: p.id,
      });
    }
  }

  if (availableAccounts.length === 0) {
    const msg = platform === "instagram"
      ? "لا يوجد حساب Instagram Business مرتبط بأي صفحة Facebook."
      : "لا توجد صفحات Facebook مفوضة لهذا الحساب.";
    await appendLog(env, stateRec.uid, { platform, action: "error", status: "error", detail: msg });
    return redirectToApp(env, platform, "error", msg);
  }

  let grantedScopes: string[] = [];
  try {
    const permResp = await fetch(
      `https://graph.facebook.com/${env.META_GRAPH_VERSION}/me/permissions?access_token=${encodeURIComponent(tokenData.access_token)}`,
    );
    if (permResp.ok) {
      const permData = (await permResp.json()) as {
        data?: Array<{ permission: string; status: string }>;
      };
      grantedScopes = (permData.data ?? [])
        .filter((p) => p.status === "granted" && Boolean(p.permission))
        .map((p) => p.permission);
    }
  } catch {
    // Keep empty rather than assuming unverified scopes
  }

  const selected = availableAccounts[0];
  const stored: StoredTokenRecord = {
    platform,
    uid: stateRec.uid,
    accessToken: selected.accessToken || tokenData.access_token,
    userAccessToken: tokenData.access_token,
    expiresAtMs: Date.now() + (tokenData.expires_in ?? 3600) * 1000,
    accountId: selected.accountId,
    accountLabel: selected.label,
    grantedScopes,
    availableAccounts,
  };
  await env.OAUTH_KV.put(tokenKvKey(stateRec.uid, platform), await encryptJson(env, stored));
  await appendLog(env, stateRec.uid, {
    platform,
    action: "connect",
    status: "ok",
    detail: `تم الربط بنجاح (${availableAccounts.length} حساب/صفحة متاحة).`,
  });
  return redirectToApp(env, platform, "connected");
}

export async function getMetaInsights(
  env: Env,
  rec: StoredTokenRecord,
): Promise<Response> {
  if (!rec.accountId) {
    return jsonResponse({ summary: "اختر صفحة/حساباً مرتبطاً أولاً.", metrics: {} });
  }
  const fields = rec.platform === "facebook"
    ? "name,followers_count,fan_count"
    : "username,followers_count,media_count";
  const r = await fetch(
    `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}?fields=${fields}&access_token=${encodeURIComponent(rec.accessToken)}`,
  );
  const data = (await r.json()) as {
    followers_count?: number;
    fan_count?: number;
    media_count?: number;
    error?: { message?: string };
  };
  if (!r.ok) {
    return jsonResponse({ error: data.error?.message || "تعذر جلب إحصائيات Meta." }, 502);
  }
  return jsonResponse({
    summary: rec.platform === "facebook" ? "إحصائيات صفحة Facebook" : "إحصائيات Instagram Business",
    metrics: rec.platform === "facebook"
      ? {
          "المتابعون": String(data.followers_count ?? 0),
          "الإعجابات": String(data.fan_count ?? 0),
        }
      : {
          "المتابعون": String(data.followers_count ?? 0),
          "المنشورات": String(data.media_count ?? 0),
        },
  });
}

export async function getMetaComments(
  env: Env,
  rec: StoredTokenRecord,
): Promise<Response> {
  if (!rec.accountId) return jsonResponse({ comments: [] });
  const endpoint = rec.platform === "facebook"
    ? `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/feed?fields=id,message,comments.limit(5){id,from,message,created_time}&limit=3&access_token=${encodeURIComponent(rec.accessToken)}`
    : `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/media?fields=id,caption,comments.limit(5){id,username,text,timestamp}&limit=3&access_token=${encodeURIComponent(rec.accessToken)}`;
  const r = await fetch(endpoint);
  const data = (await r.json()) as {
    data?: Array<{
      comments?: {
        data?: Array<{
          id: string;
          from?: { name?: string };
          username?: string;
          message?: string;
          text?: string;
          created_time?: string;
          timestamp?: string;
        }>;
      };
    }>;
    error?: { message?: string };
  };
  if (!r.ok) return jsonResponse({ error: data.error?.message || "تعذر جلب التعليقات." }, 502);
  const comments: CommentSummary[] = [];
  for (const item of data.data ?? []) {
    for (const c of item.comments?.data ?? []) {
      comments.push({
        id: c.id,
        author: c.from?.name || c.username || "مستخدم",
        text: (c.message || c.text || "").slice(0, 300),
        createdAt: (c.created_time || c.timestamp || "").slice(0, 10),
      });
    }
  }
  return jsonResponse({ comments: comments.slice(0, 15) });
}

export async function publishMeta(
  env: Env,
  uid: string,
  rec: StoredTokenRecord,
  payload: { caption?: string; mediaUrl?: string; mediaKind?: string },
): Promise<Response> {
  const caption = (payload.caption || "").trim().slice(0, 2200);
  const mediaUrl = (payload.mediaUrl || "").trim();
  const kind = (payload.mediaKind || "text").toLowerCase();

  if (!rec.accountId) {
    return jsonResponse({ error: "لم يُعثر على صفحة/حساب Meta مرتبط." }, 400);
  }

  if (rec.platform === "facebook") {
    let url = `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/feed`;
    const form = new URLSearchParams({ access_token: rec.accessToken });
    if (kind === "photo") {
      const safeMedia = validatePublicHttpsMediaUrl(mediaUrl);
      if (!safeMedia) {
        return jsonResponse({ error: "نشر صورة على Facebook يتطلب رابط وسائط HTTPS عام وآمن." }, 400);
      }
      url = `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/photos`;
      form.set("url", safeMedia);
      if (caption) form.set("caption", caption);
    } else if (kind === "video") {
      const safeMedia = validatePublicHttpsMediaUrl(mediaUrl);
      if (!safeMedia) {
        return jsonResponse({ error: "نشر فيديو على Facebook يتطلب رابط وسائط HTTPS عام وآمن." }, 400);
      }
      url = `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/videos`;
      form.set("file_url", safeMedia);
      if (caption) form.set("description", caption);
    } else if (kind === "text") {
      if (!caption) {
        return jsonResponse({ error: "أدخل نص المنشور قبل الإرسال إلى Facebook." }, 400);
      }
      form.set("message", caption);
    } else {
      return jsonResponse({ error: "نوع المنشور غير مدعوم على Facebook." }, 400);
    }
    const r = await fetch(url, { method: "POST", body: form });
    const data = (await r.json()) as { id?: string; post_id?: string; error?: { message?: string } };
    if (!r.ok) {
      const msg = data.error?.message || "فشل النشر على Facebook.";
      await appendLog(env, uid, { platform: "facebook", action: "error", status: "error", detail: msg });
      return jsonResponse({ error: msg }, 502);
    }
    const postId = data.post_id || data.id || "";
    const statusText = `تم النشر على صفحة Facebook (${kind}).`;
    await appendLog(env, uid, { platform: "facebook", action: "publish", status: "ok", postId, detail: statusText });
    return jsonResponse({ postId, status: statusText });
  }

  // Instagram: image OR reels/video container + publish
  const safeIgMedia = validatePublicHttpsMediaUrl(mediaUrl);
  if (!safeIgMedia) {
    return jsonResponse({ error: "Instagram يتطلب رابط وسائط HTTPS عام وآمن." }, 400);
  }
  const isReels = kind === "reels" || kind === "video";
  const createForm = new URLSearchParams({
    caption,
    access_token: rec.accessToken,
  });
  if (isReels) {
    createForm.set("media_type", "REELS");
    createForm.set("video_url", safeIgMedia);
  } else {
    createForm.set("image_url", safeIgMedia);
  }
  const createResp = await fetch(
    `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/media`,
    { method: "POST", body: createForm },
  );
  const created = (await createResp.json()) as { id?: string; error?: { message?: string } };
  if (!createResp.ok || !created.id) {
    const msg = created.error?.message || "فشل إنشاء حاوية Instagram.";
    await appendLog(env, uid, { platform: "instagram", action: "error", status: "error", detail: msg });
    return jsonResponse({ error: msg }, 502);
  }

  if (isReels) {
    // Poll processing status briefly before publishing
    let finished = false;
    for (let attempt = 0; attempt < 4; attempt++) {
      const stResp = await fetch(
        `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(created.id)}?fields=status_code&access_token=${encodeURIComponent(rec.accessToken)}`,
      );
      const stData = (await stResp.json()) as { status_code?: string };
      if (stData.status_code === "FINISHED") {
        finished = true;
        break;
      }
      if (stData.status_code === "ERROR") {
        const msg = "فشلت معالجة فيديو Reels لدى Instagram.";
        await appendLog(env, uid, { platform: "instagram", action: "error", status: "error", detail: msg });
        return jsonResponse({ error: msg }, 502);
      }
      await new Promise((r) => setTimeout(r, 1500));
    }
    if (!finished) {
      return jsonResponse({
        postId: created.id,
        status: "تم إنشاء حاوية Reels وجارٍ المعالجة لدى Instagram. أعد الفحص بعد لحظات.",
      });
    }
  }

  const pubForm = new URLSearchParams({
    creation_id: created.id,
    access_token: rec.accessToken,
  });
  const pubResp = await fetch(
    `https://graph.facebook.com/${env.META_GRAPH_VERSION}/${encodeURIComponent(rec.accountId)}/media_publish`,
    { method: "POST", body: pubForm },
  );
  const published = (await pubResp.json()) as { id?: string; error?: { message?: string } };
  if (!pubResp.ok) {
    const msg = published.error?.message || "فشل نشر منشور Instagram.";
    await appendLog(env, uid, { platform: "instagram", action: "error", status: "error", detail: msg });
    return jsonResponse({ error: msg }, 502);
  }
  const statusText = isReels ? "تم نشر Reels على Instagram." : "تم نشر الصورة على Instagram.";
  await appendLog(env, uid, { platform: "instagram", action: "publish", status: "ok", postId: published.id || "", detail: statusText });
  return jsonResponse({ postId: published.id || "", status: statusText });
}

export async function revokeMeta(env: Env, rec: StoredTokenRecord): Promise<boolean> {
  const tokenToRevoke = rec.userAccessToken || rec.accessToken;
  try {
    const r = await fetch(
      `https://graph.facebook.com/${env.META_GRAPH_VERSION}/me/permissions?access_token=${encodeURIComponent(tokenToRevoke)}`,
      { method: "DELETE" },
    );
    return r.ok;
  } catch {
    return false;
  }
}
