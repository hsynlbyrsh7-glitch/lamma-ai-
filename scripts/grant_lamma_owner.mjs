#!/usr/bin/env node
/**
 * LAMMA AI — One-time trusted Owner provisioning script (Firebase Admin SDK).
 *
 * Security rules:
 * - Run ONLY from your own trusted machine or Google Cloud Shell.
 * - NEVER bundle this script, any Service Account JSON, or any UID inside the Android APK.
 * - Strictly targets the LAMMA AI named Firestore database so no other database/app is affected.
 *
 * Usage:
 *   npm install firebase-admin
 *   export GOOGLE_APPLICATION_CREDENTIALS="/path/to/serviceAccount.json"   # optional in Cloud Shell with ADC
 *   export OWNER_UID="PUT_YOUR_FIREBASE_AUTH_UID_HERE"
 *   node scripts/grant_lamma_owner.mjs --dry-run   # preview only (no changes)
 *   node scripts/grant_lamma_owner.mjs             # apply dual-verification grant
 */

import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

const DEFAULT_PROJECT_ID = "gen-lang-client-0626398846";
const DEFAULT_DATABASE_ID = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e";
const UID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

const ownerUid = (process.env.OWNER_UID || "").trim();
const projectId = (process.env.FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID).trim();
const databaseId = (process.env.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID).trim();
const isDryRun = process.argv.includes("--dry-run");

if (!ownerUid || !UID_REGEX.test(ownerUid)) {
  console.error("ERROR: Set a valid OWNER_UID environment variable before running.");
  console.error('Example: export OWNER_UID="your_firebase_user_uid"');
  process.exit(1);
}

if (!databaseId || databaseId === "(default)") {
  console.error("ERROR: Refusing to run against (default) database to protect other apps.");
  process.exit(1);
}

async function main() {
  const app = initializeApp({
    credential: applicationDefault(),
    projectId,
  });

  const auth = getAuth(app);
  const db = getFirestore(app, databaseId);

  const user = await auth.getUser(ownerUid);
  const existingClaims = user.customClaims || {};
  const nextClaims = {
    ...existingClaims,
    lammaOwner: true,
  };

  console.log("=== LAMMA AI Owner Dual-Verification Setup ===");
  console.log(`Project ID : ${projectId}`);
  console.log(`Database ID: ${databaseId}`);
  console.log(`Target UID : ${ownerUid}`);
  console.log(`Auth Email : ${user.email || "(no email)"}`);
  console.log(`Mode       : ${isDryRun ? "DRY RUN (no writes)" : "LIVE APPLY"}`);
  console.log(`Claims     : ${JSON.stringify(nextClaims)}`);
  console.log(`Firestore  : admins/${ownerUid}`);

  if (isDryRun) {
    console.log("Dry run complete. Re-run without --dry-run to apply.");
    return;
  }

  // Step 1: Set server-signed Custom Claim (preserves existing claims).
  await auth.setCustomUserClaims(ownerUid, nextClaims);

  // Step 2: Create/update /admins/{uid} marker in the dedicated LAMMA AI database only.
  await db.collection("admins").doc(ownerUid).set(
    {
      role: "owner",
      source: "admin_sdk_grant_script",
      grantedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  // Step 3: Revoke old refresh tokens so client receives the updated claim on next sign-in/refresh.
  await auth.revokeRefreshTokens(ownerUid);

  console.log("SUCCESS: Dual owner verification is now configured.");
  console.log("Next step: Sign out and sign back in inside LAMMA AI so OWNER BRAIN unlocks.");
}

main().catch((err) => {
  console.error("FAILED:", err?.message || err);
  process.exit(1);
});
