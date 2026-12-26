import { decryptJson, encryptJson } from "./crypto";
import { BrokerPlatform, Env, PublishLogEntry } from "./types";

const MAX_LOGS = 50;

function logKey(uid: string, platform: BrokerPlatform): string {
  return `logs:${uid}:${platform}`;
}

export async function appendLog(
  env: Env,
  uid: string,
  entry: Omit<PublishLogEntry, "id" | "timestampIso">,
): Promise<void> {
  const existing = await readLogs(env, uid, entry.platform);
  const next: PublishLogEntry = {
    ...entry,
    id: crypto.randomUUID(),
    timestampIso: new Date().toISOString(),
  };
  const updated = [next, ...existing].slice(0, MAX_LOGS);
  await env.OAUTH_KV.put(logKey(uid, entry.platform), await encryptJson(env, updated));
}

export async function readLogs(
  env: Env,
  uid: string,
  platform: BrokerPlatform,
): Promise<PublishLogEntry[]> {
  const raw = await env.OAUTH_KV.get(logKey(uid, platform));
  if (!raw) return [];
  const parsed = await decryptJson<PublishLogEntry[]>(env, raw);
  return Array.isArray(parsed) ? parsed : [];
}

export async function clearLogs(env: Env, uid: string, platform: BrokerPlatform): Promise<void> {
  await env.OAUTH_KV.delete(logKey(uid, platform));
}
