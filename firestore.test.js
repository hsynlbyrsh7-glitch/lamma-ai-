const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "owner_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any LAMMA AI collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("system_config").doc("banner").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      preferredDialect: "LIBYAN",
      voiceEnabled: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("teams").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("research").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("content_items").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("social_drafts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("audit_logs").get());
});

test("Admin gate and system_config prevent client self-escalation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "owner" });
    await ctx.firestore().collection("system_config").doc("status").set({
      key: "platform_mode",
      value: "active",
      updatedAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice cannot self-promote or read admin list or read another admin doc
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ role: "owner" }));
  await assertFails(aliceDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(aliceDb.collection("admins").get());
  // Owner can read own admin marker, cannot mutate/delete/list or promote others from client
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(adminDb.collection("admins").doc(ADMIN_UID).update({ role: "super_owner" }));
  await assertFails(adminDb.collection("admins").doc(ADMIN_UID).delete());
  await assertFails(adminDb.collection("admins").doc(BOB_UID).set({ role: "owner" }));
  await assertFails(adminDb.collection("admins").get());
  // Non-admin reading own UID returns exists=false cleanly
  await assertSucceeds(aliceDb.collection("admins").doc(ALICE_UID).get());

  // system_config: signed-in user can get single doc, cannot list/write/delete
  await assertSucceeds(aliceDb.collection("system_config").doc("status").get());
  await assertFails(aliceDb.collection("system_config").get());
  await assertFails(aliceDb.collection("system_config").doc("status").update({
    key: "platform_mode",
    value: "hacked",
    updatedAt: now,
  }));

  // Verified admin can list/write/delete system_config
  await assertSucceeds(adminDb.collection("system_config").get());
  await assertSucceeds(adminDb.collection("system_config").doc("status").update({
    key: "platform_mode",
    value: "maintenance",
    updatedAt: now,
  }));
  await assertSucceeds(adminDb.collection("system_config").doc("status").delete());
});

test("User profile, conversations, messages, and expanded memories", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ali Benghazi",
      email: "ali@example.com",
      preferredDialect: "LIBYAN",
      voiceEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Conversation with new orchestrator agentId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "خطة عمل",
      agentId: "orchestrator",
      dialect: "LIBYAN",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1")
      .set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        role: "model",
        text: "تم التخطيط",
        agentId: "analyst",
        createdAt: created,
      })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1")
      .update({ text: "Tampered" })
  );

  // Expanded memory categories
  for (const category of ["DECISION", "TASK_RESULT", "AGENT_MEMORY"]) {
    await assertSucceeds(
      aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc(`mem_${category}`).set({
        userId: ALICE_UID,
        title: `Memory ${category}`,
        content: "Valid memory content",
        category,
        createdAt: created,
        updatedAt: created,
      })
    );
  }
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_bad").set({
      userId: ALICE_UID,
      title: "Bad",
      content: "Invalid category",
      category: "INVALID_CAT",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_DECISION").update({
      title: "Updated Decision",
      updatedAt: updated,
    })
  );
});

test("Custom teams, projects, research, content items, social drafts, tasks, and audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Teams
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("teams").doc("team_1").set({
      userId: ALICE_UID,
      name: "فريق إطلاق تطبيق",
      description: "فريق متكامل لإطلاق التطبيق",
      members: [
        { roleId: "orchestrator", nameAr: "المدير", instructions: "ينسق المهام" },
        { roleId: "marketing", nameAr: "التسويق", instructions: "يكتب الخطة" },
      ],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("teams").doc("team_empty").set({
      userId: ALICE_UID,
      name: "Empty",
      description: "",
      members: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("teams").get());

  // Projects
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      name: "MyApp.zip",
      projectType: "APK_IMPORT",
      status: "REVIEWED",
      summary: "3 ملاحظات أمان",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_bad").set({
      userId: ALICE_UID,
      name: "Bad",
      projectType: "UNKNOWN",
      status: "ACTIVE",
      summary: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get());

  // Research (immutable)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("research").doc("res_1").set({
      userId: ALICE_UID,
      title: "ملخص مقال",
      url: "https://example.com",
      summary: "نقاط رئيسية",
      sourceType: "URL_SUMMARY",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("research").doc("res_1").update({ title: "Edit" })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("research").get());

  // Content Studio
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("content_items").doc("cnt_1").set({
      userId: ALICE_UID,
      title: "سيناريو فيديو",
      contentType: "SCRIPT",
      body: "المشهد الأول...",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("content_items").doc("cnt_1").update({
      body: "المشهد المعدّل...",
      updatedAt: updated,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("content_items").get());

  // Social Drafts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("social_drafts").doc("soc_1").set({
      userId: ALICE_UID,
      platform: "TELEGRAM",
      title: "إعلان الإطلاق",
      caption: "مرحباً بالجميع",
      mediaNote: "",
      status: "SCHEDULED_LOCAL",
      scheduledAtLabel: "2026-12-24 10:00",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("social_drafts").doc("soc_bad").set({
      userId: ALICE_UID,
      platform: "MYSPACE",
      title: "Bad",
      caption: "Bad",
      mediaNote: "",
      status: "DRAFT",
      scheduledAtLabel: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("social_drafts").get());

  // Tasks
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "تشغيل فريق الوكلاء",
      kind: "AGENT_RUN",
      status: "RUNNING",
      progress: 40,
      resultSummary: "جاري التحليل",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      progress: 120,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      status: "DONE",
      progress: 100,
      resultSummary: "مكتمل",
      updatedAt: updated,
    })
  );

  // Audit logs (immutable)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1").set({
      userId: ALICE_UID,
      action: "CREATE_DRAFT",
      section: "SOCIAL",
      status: "OK",
      detail: "Created Telegram draft",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1").update({ status: "WARN" })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("audit_logs").get());
});

test("V2.1: social_connections & service_controls are owner-only; task_reports are immutable & validated", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "owner" });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Non-admin CANNOT read or write social_connections or service_controls even under own UID
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("social_connections").doc("FACEBOOK").set({
      userId: ALICE_UID,
      platform: "FACEBOOK",
      connectionStatus: "NEEDS_OAUTH_SETUP",
      accountLabel: "",
      requiredPermissions: ["pages_show_list"],
      grantedPermissions: [],
      missingPermissions: ["pages_show_list"],
      lastError: "",
      lastCheckedAtLabel: "2026-12-23",
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("service_controls").get());

  // Verified admin CAN manage own social_connections and service_controls
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).collection("social_connections").doc("FACEBOOK").set({
      userId: ADMIN_UID,
      platform: "FACEBOOK",
      connectionStatus: "NEEDS_OAUTH_SETUP",
      accountLabel: "",
      requiredPermissions: ["pages_show_list", "pages_read_engagement"],
      grantedPermissions: [],
      missingPermissions: ["pages_show_list", "pages_read_engagement"],
      lastError: "Meta App OAuth not linked yet",
      lastCheckedAtLabel: "2026-12-23 11:00",
      updatedAt: now,
    })
  );
  // Reject secret password field in social_connections
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).collection("social_connections").doc("TELEGRAM").set({
      userId: ADMIN_UID,
      platform: "TELEGRAM",
      connectionStatus: "CONNECTED",
      accountLabel: "bot",
      password: "secret",
      requiredPermissions: [],
      grantedPermissions: [],
      missingPermissions: [],
      lastError: "",
      lastCheckedAtLabel: "2026-12-23",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).collection("service_controls").doc("ai_core").set({
      userId: ADMIN_UID,
      serviceId: "ai_core",
      serviceNameAr: "الذكاء الاصطناعي الرئيسي",
      enabled: true,
      runtimeState: "WORKING",
      connectionState: "متصل",
      permissionState: "App Check + Auth",
      testState: "PASSED",
      lastCheckedAtLabel: "2026-12-23 11:00",
      lastError: "",
      reasonNotActive: "",
      updatedAt: now,
    })
  );
  // Invalid runtimeState rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).collection("service_controls").doc("ai_core").update({
      runtimeState: "FAKE_OK",
      updatedAt: now,
    })
  );

  // Task reports: owner can create (with accuracyScore = -1 meaning unevaluable), cannot tamper
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("task_reports").doc("rep_1").set({
      userId: ALICE_UID,
      taskName: "تلخيص صفحة ويب",
      taskType: "RESEARCH",
      section: "RESEARCH",
      agentId: "research",
      durationMs: 1450,
      status: "DONE",
      qualityScore: 85,
      accuracyScore: -1,
      completionScore: 100,
      finalGrade: "VERY_GOOD",
      errorsText: "",
      sourcesText: "https://example.com",
      toolsUsedText: "OkHttp + Gemini",
      completedWork: "تم جلب الصفحة وتلخيصها",
      incompleteWork: "",
      suggestions: "لا توجد ملاحظات",
      dateLabel: "2026-12-23",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("task_reports").doc("rep_1").update({ qualityScore: 100 })
  );
  await assertFails(
    adminDb.collection("users").doc(ALICE_UID).collection("task_reports").get()
  );
});

test("Admins-doc-only owner verification: claim-only denied, self-escalation denied, admins/{uid} doc allowed", async () => {
  const CLAIM_ONLY_UID = "claim_only_222";
  const OWNER_DOC_UID = "owner_doc_333";
  const OTHER_USER_UID = "regular_user_444";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(OWNER_DOC_UID).set({ role: "owner" });
    await ctx.firestore().collection("system_config").doc("mode").set({
      key: "mode",
      value: "normal",
      updatedAt: now,
    });
  });

  const claimOnlyDb = testEnv.authenticatedContext(CLAIM_ONLY_UID, { lammaOwner: true }).firestore();
  const regularDb = testEnv.authenticatedContext(OTHER_USER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_DOC_UID).firestore();

  const servicePayload = (uid) => ({
    userId: uid,
    serviceId: "main_ai",
    serviceNameAr: "العقل الرئيسي",
    enabled: true,
    runtimeState: "WORKING",
    connectionState: "متصل",
    permissionState: "App Check",
    testState: "PASSED",
    lastCheckedAtLabel: "2026-12-23",
    lastError: "",
    reasonNotActive: "",
    updatedAt: now,
  });

  // Case 1: Custom Claim lammaOwner=true WITHOUT /admins/{uid} doc -> DENIED
  await assertFails(claimOnlyDb.collection("system_config").get());
  await assertFails(claimOnlyDb.collection("system_config").doc("mode").update({
    key: "mode",
    value: "tampered",
    updatedAt: now,
  }));
  await assertFails(claimOnlyDb.collection("users").doc(CLAIM_ONLY_UID).collection("social_connections").get());
  await assertFails(claimOnlyDb.collection("users").doc(CLAIM_ONLY_UID).collection("service_controls").doc("main_ai").set(servicePayload(CLAIM_ONLY_UID)));
  await assertFails(claimOnlyDb.collection("admins").doc(CLAIM_ONLY_UID).set({ role: "owner" }));

  // Case 2: Regular user can read own non-existent /admins/{uid} doc (returns exists=false),
  // CANNOT create/update/delete any /admins doc, list /admins, or access owner resources
  await assertSucceeds(regularDb.collection("admins").doc(OTHER_USER_UID).get());
  await assertFails(regularDb.collection("admins").doc(OWNER_DOC_UID).get());
  await assertFails(regularDb.collection("admins").get());
  await assertFails(regularDb.collection("admins").doc(OTHER_USER_UID).set({ role: "owner" }));
  await assertFails(regularDb.collection("admins").doc(OWNER_DOC_UID).update({ role: "hijacked" }));
  await assertFails(regularDb.collection("admins").doc(OWNER_DOC_UID).delete());
  await assertFails(regularDb.collection("system_config").get());
  await assertFails(regularDb.collection("users").doc(OTHER_USER_UID).collection("service_controls").get());

  // Case 3: Provisioned /admins/{uid} doc (no Custom Claim) -> ALLOWED on owner resources,
  // still CANNOT list/modify/delete/create /admins docs from client
  await assertSucceeds(ownerDb.collection("admins").doc(OWNER_DOC_UID).get());
  await assertFails(ownerDb.collection("admins").get());
  await assertFails(ownerDb.collection("admins").doc(OTHER_USER_UID).set({ role: "owner" }));
  await assertFails(ownerDb.collection("admins").doc(OWNER_DOC_UID).delete());
  await assertSucceeds(ownerDb.collection("system_config").get());
  await assertSucceeds(ownerDb.collection("system_config").doc("mode").update({
    key: "mode",
    value: "verified_owner",
    updatedAt: now,
  }));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_DOC_UID).collection("service_controls").doc("main_ai").set(servicePayload(OWNER_DOC_UID)));
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_DOC_UID).collection("service_controls").get());
});

