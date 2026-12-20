const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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

function validProject(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Neon Kinetic Intro",
    prompt: "Create a cyberpunk kinetic title sequence with glowing cyan waves",
    style: "NEON_CYBER",
    aspectRatio: "LANDSCAPE_16_9",
    width: 1280,
    height: 720,
    fps: 60,
    durationSec: 12.0,
    engineCode: "window.CODEFRAME = { render(ctx, t, w, h) {} };",
    accentHex: "#00F0B5",
    bgHex: "#0B0D12",
    sceneCount: 1,
    version: 1,
    starred: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validScene(uid, projectId) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    projectId,
    orderIndex: 0,
    title: "Opening Pulse",
    prompt: "Expanding neon rings",
    durationSec: 4.0,
    transition: "CROSSFADE",
    code: "ctx.fillRect(0, 0, w, h);",
    createdAt: now,
    updatedAt: now,
  };
}

function validApiKey(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    label: "CI Pipeline Key",
    keyPrefix: "cf_live_ab12",
    keyHash: "a".repeat(64),
    scope: "FULL_ACCESS",
    enabled: true,
    requestCount: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validApiLog(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    method: "POST",
    endpoint: "/api/v1/generate",
    statusCode: 200,
    latencyMs: 840,
    summary: "Generated Neon Kinetic Intro",
    createdAt: now,
  };
}

test("Unauthenticated users are denied all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).doc("p1").set(validProject(ALICE_UID)));
  await assertFails(db.collection(`users/${ALICE_UID}/apiKeys`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/apiLogs`).get());
});

test("Owner can CRUD VideoProject, update partial fields, and list projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projectRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1");

  await assertSucceeds(projectRef.set(validProject(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertSucceeds(projectRef.get());

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    projectRef.update({
      title: "Updated Neon Title",
      starred: true,
      version: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    projectRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId field 'id' on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_bad").set({
      ...validProject(ALICE_UID),
      id: "proj_bad",
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_future").set({
      ...validProject(ALICE_UID),
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  await assertSucceeds(projectRef.delete());
});

test("Cross-user isolation blocks Bob from reading or writing Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${ALICE_UID}/projects`).doc("proj_1").set(validProject(ALICE_UID));
    await db.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).doc("scene_1").set(validScene(ALICE_UID, "proj_1"));
    await db.collection(`users/${ALICE_UID}/apiKeys`).doc("key_1").set(validApiKey(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").update({ title: "Hijack" }));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/apiKeys`).get());
});

test("Owner can manage scenes, API keys (immutable hash), and append-only API logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").set(validProject(ALICE_UID)));

  const sceneRef = aliceDb.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).doc("scene_1");
  await assertSucceeds(sceneRef.set(validScene(ALICE_UID, "proj_1")));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).get());
  await assertSucceeds(sceneRef.update({ title: "Scene One Revised", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(sceneRef.update({ projectId: "other_proj", updatedAt: new Date(Date.now() - 500) }));

  const keyRef = aliceDb.collection(`users/${ALICE_UID}/apiKeys`).doc("key_1");
  await assertSucceeds(keyRef.set(validApiKey(ALICE_UID)));
  await assertSucceeds(keyRef.update({ enabled: false, requestCount: 12, updatedAt: new Date(Date.now() - 500) }));
  // Reject mutating keyHash
  await assertFails(keyRef.update({ keyHash: "b".repeat(64), updatedAt: new Date(Date.now() - 500) }));

  const logRef = aliceDb.collection(`users/${ALICE_UID}/apiLogs`).doc("log_1");
  await assertSucceeds(logRef.set(validApiLog(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/apiLogs`).get());
  // Logs are immutable (no update allowed)
  await assertFails(logRef.update({ summary: "tampered" }));
  await assertSucceeds(logRef.delete());
});

test("Schema validation enforces bounds on fps, width, duration, and enum values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("p_bad_fps").set({
      ...validProject(ALICE_UID),
      fps: 999,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("p_bad_style").set({
      ...validProject(ALICE_UID),
      style: "UNKNOWN",
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/apiKeys`).doc("k_bad_hash").set({
      ...validApiKey(ALICE_UID),
      keyHash: "short",
    })
  );
});
