/**
 * LAMMA AI — Cloudflare Workers OAuth Broker Router (Scaffold Only — NOT Deployed)
 */
import { verifyOwnerFirebaseJwt } from "./auth";
import { decryptJson, encryptJson, randomToken } from "./crypto";
import { appendLog, clearLogs, readLogs } from "./logs";
import {
  getMetaComments,
  getMetaInsights,
  handleMetaCallback,
  initMetaOAuth,
  publishMeta,
  revokeMeta,
} from "./providers/meta";
import {
  ensureFreshTikTokToken,
  getTikTokInsights,
  handleTikTokCallback,
  initTikTokOAuth,
  publishTikTok,
  revokeTikTok,
} from "./providers/tiktok";
import {
  BrokerPlatform,
  Env,
  jsonResponse,
  OAuthStateRecord,
  parsePlatform,
  redirectToApp,
  StoredTokenRecord,
  tokenKvKey,
} from "./types";

async function loadToken(env: Env, uid: string, platform: BrokerPlatform): Promise<StoredTokenRecord | null> {
  const raw = await env.OAUTH_KV.get(tokenKvKey(uid, platform));
  if (!raw) return null;
  return decryptJson<StoredTokenRecord>(env, raw);
}

async function handleStatus(env: Env, uid: string, platform: BrokerPlatform): Promise<Response> {
  let rec = await loadToken(env, uid, platform);
  if (!rec) {
    return jsonResponse({
      connected: false,
      accountLabel: "",
      grantedScopes: [],
      availableAccounts: [],
      note: "لا يوجد حساب مربوط على الخادم بعد.",
      expiresAtLabel: "",
    });
  }
  if (platform === "tiktok") {
    rec = await ensureFreshTikTokToken(env, uid, rec);
  }
  const expired = Date.now() >= rec.expiresAtMs;
  return jsonResponse({
    connected: !expired,
    accountId: rec.accountId,
    accountLabel: rec.accountLabel,
    grantedScopes: rec.grantedScopes,
    availableAccounts: (rec.availableAccounts ?? []).map((a) => ({
      accountId: a.accountId,
      label: a.label,
    })),
    note: expired ? "انتهت صلاحية الرمز؛ يرجى تجديد الربط." : "",
    expiresAtLabel: new Date(rec.expiresAtMs).toISOString(),
  });
}

async function handleSelectAccount(
  request: Request,
  env: Env,
  uid: string,
  platform: BrokerPlatform,
): Promise<Response> {
  const rec = await loadToken(env, uid, platform);
  if (!rec) return jsonResponse({ error: "الحساب غير متصل." }, 404);
  const body = (await request.json().catch(() => ({}))) as { accountId?: unknown };
  const requestedId = typeof body.accountId === "string" ? body.accountId.trim() : "";
  if (!requestedId) return jsonResponse({ error: "معرّف الحساب غير صالح." }, 400);
  const target = (rec.availableAccounts ?? []).find((a) => a.accountId === requestedId);
  if (!target) return jsonResponse({ error: "الحساب المطلوب غير موجود ضمن الصفحات المفوضة." }, 404);
  const updated: StoredTokenRecord = {
    ...rec,
    accountId: target.accountId,
    accountLabel: target.label,
    accessToken: target.accessToken || rec.accessToken,
  };
  await env.OAUTH_KV.put(tokenKvKey(uid, platform), await encryptJson(env, updated));
  return jsonResponse({ selected: true, accountId: updated.accountId, accountLabel: updated.accountLabel });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (request.method === "GET" && path === "/health") {
      return jsonResponse({
        ok: true,
        service: "lamma-oauth-broker",
        metaConfigured: Boolean(env.META_APP_ID && env.META_APP_SECRET),
        tiktokConfigured: Boolean(env.TIKTOK_CLIENT_KEY && env.TIKTOK_CLIENT_SECRET),
        tiktokAudited: env.TIKTOK_AUDITED === "true",
      });
    }

    const cbMatch = path.match(/^\/auth\/(facebook|instagram|tiktok)\/callback$/);
    if (request.method === "GET" && cbMatch) {
      const platform = parsePlatform(cbMatch[1]);
      if (!platform) return jsonResponse({ error: "منصة غير مدعومة." }, 400);
      const err = url.searchParams.get("error_description") || url.searchParams.get("error");
      if (err) return redirectToApp(env, platform, "error", err);
      const code = url.searchParams.get("code");
      const state = url.searchParams.get("state");
      if (!code || !state) return redirectToApp(env, platform, "error", "missing_code_or_state");
      const stateKey = `state:${state}`;
      const rawState = await env.OAUTH_KV.get(stateKey);
      await env.OAUTH_KV.delete(stateKey);
      if (!rawState) return redirectToApp(env, platform, "error", "invalid_or_expired_state");
      const stateRec = await decryptJson<OAuthStateRecord>(env, rawState);
      if (
        !stateRec ||
        stateRec.platform !== platform ||
        typeof stateRec.createdAtMs !== "number" ||
        Date.now() - stateRec.createdAtMs > 10 * 60_000
      ) {
        return redirectToApp(env, platform, "error", "state_mismatch_or_expired");
      }
      try {
        return platform === "tiktok"
          ? await handleTikTokCallback(env, url, stateRec, code)
          : await handleMetaCallback(env, url, stateRec, platform, code);
      } catch (e) {
        return redirectToApp(env, platform, "error", e instanceof Error ? e.message : "exchange_failed");
      }
    }

    const auth = await verifyOwnerFirebaseJwt(request, env);
    if (auth instanceof Response) return auth;

    const initMatch = path.match(/^\/auth\/(facebook|instagram|tiktok)\/init$/);
    if (request.method === "POST" && initMatch) {
      const platform = parsePlatform(initMatch[1]);
      if (!platform) return jsonResponse({ error: "منصة غير مدعومة." }, 400);
      const state = randomToken(32);
      return platform === "tiktok"
        ? initTikTokOAuth(env, url, auth.uid, state)
        : initMetaOAuth(env, url, auth.uid, platform, state);
    }

    const socialMatch = path.match(
      /^\/social\/(facebook|instagram|tiktok)\/(status|accounts|select-account|insights|comments|logs|publish|revoke)$/,
    );
    if (socialMatch) {
      const platform = parsePlatform(socialMatch[1]);
      const action = socialMatch[2];
      if (!platform) return jsonResponse({ error: "منصة غير مدعومة." }, 400);

      if (action === "status" && request.method === "GET") return handleStatus(env, auth.uid, platform);
      if (action === "accounts" && request.method === "GET") {
        const rec = await loadToken(env, auth.uid, platform);
        return jsonResponse({
          selectedAccountId: rec?.accountId || "",
          accounts: (rec?.availableAccounts ?? []).map((a) => ({ accountId: a.accountId, label: a.label })),
        });
      }
      if (action === "select-account" && request.method === "POST") {
        return handleSelectAccount(request, env, auth.uid, platform);
      }
      if (action === "logs" && request.method === "GET") {
        return jsonResponse({ logs: await readLogs(env, auth.uid, platform) });
      }
      if (action === "insights" && request.method === "GET") {
        const rec = await loadToken(env, auth.uid, platform);
        if (!rec) return jsonResponse({ error: "الحساب غير متصل." }, 404);
        if (platform !== "tiktok" && Date.now() >= rec.expiresAtMs) {
          return jsonResponse({ error: "انتهت صلاحية جلسة Meta. يرجى تجديد الربط." }, 401);
        }
        return platform === "tiktok" ? getTikTokInsights(env, auth.uid, rec) : getMetaInsights(env, rec);
      }
      if (action === "comments" && request.method === "GET") {
        if (platform === "tiktok") {
          return jsonResponse({ comments: [], note: "قراءة تعليقات TikTok غير متاحة في واجهة Content Posting الأساسية." });
        }
        const rec = await loadToken(env, auth.uid, platform);
        if (!rec) return jsonResponse({ error: "الحساب غير متصل." }, 404);
        if (Date.now() >= rec.expiresAtMs) {
          return jsonResponse({ error: "انتهت صلاحية جلسة Meta. يرجى تجديد الربط." }, 401);
        }
        return getMetaComments(env, rec);
      }
      if (action === "publish" && request.method === "POST") {
        const payload = (await request.json().catch(() => ({}))) as {
          ownerApproved?: boolean;
          caption?: string;
          title?: string;
          mediaUrl?: string;
          mediaKind?: string;
          privacyLevel?: string;
        };
        if (payload.ownerApproved !== true) {
          return jsonResponse({ error: "موافقة المالك الصريحة مطلوبة قبل النشر." }, 403);
        }
        const rec = await loadToken(env, auth.uid, platform);
        if (!rec) return jsonResponse({ error: "الحساب غير متصل." }, 404);
        if (platform !== "tiktok" && Date.now() >= rec.expiresAtMs) {
          return jsonResponse({ error: "انتهت صلاحية جلسة Meta. يرجى تجديد الربط قبل النشر." }, 401);
        }
        return platform === "tiktok"
          ? publishTikTok(env, auth.uid, rec, payload)
          : publishMeta(env, auth.uid, rec, payload);
      }
      if (action === "revoke" && request.method === "POST") {
        const rec = await loadToken(env, auth.uid, platform);
        let providerRevoked = false;
        if (rec) {
          providerRevoked = platform === "tiktok"
            ? await revokeTikTok(env, rec)
            : await revokeMeta(env, rec);
        }
        await env.OAUTH_KV.delete(tokenKvKey(auth.uid, platform));
        await appendLog(env, auth.uid, {
          platform,
          action: "revoke",
          status: "ok",
          detail: providerRevoked
            ? "تم سحب التفويض من المنصة وحذف الرمز المشفر."
            : "تم حذف الرمز المشفر محلياً (لم يؤكد مزود الخدمة السحب).",
        });
        if (url.searchParams.get("clearLogs") === "true") await clearLogs(env, auth.uid, platform);
        return jsonResponse({ revoked: true, providerRevoked });
      }
    }

    return jsonResponse({ error: "المسار غير موجود." }, 404);
  },
};
