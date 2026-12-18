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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write user profiles, projects, or presets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      name: "Unauthorized",
      projectType: "VIDEO",
      width: 1920,
      height: 1080,
      fps: 30,
      aspectRatio: "16:9",
      documentJson: "{}",
      localUpdatedAtMs: Date.now(),
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create, update, list, and delete their own projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      name: "Cinema Reel",
      projectType: "VIDEO",
      width: 1920,
      height: 1080,
      fps: 30,
      aspectRatio: "16:9",
      documentJson: "{\"version\":1}",
      localUpdatedAtMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      name: "Cinema Reel v2",
      documentJson: "{\"version\":2}",
      localUpdatedAtMs: 1700000005000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Reject @DocumentId "id" ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      name: "Invalid ID",
      projectType: "PHOTO",
      width: 1080,
      height: 1080,
      fps: 30,
      aspectRatio: "1:1",
      documentJson: "{}",
      localUpdatedAtMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid projectType enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_3").set({
      userId: ALICE_UID,
      name: "Bad Type",
      projectType: "THREED",
      width: 1080,
      height: 1080,
      fps: 30,
      aspectRatio: "1:1",
      documentJson: "{}",
      localUpdatedAtMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").delete()
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's profile, projects, and presets", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredTheme: "DARK",
      defaultExportQuality: "HIGH",
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(ALICE_UID).collection("projects").doc("alice_proj").set({
      userId: ALICE_UID,
      name: "Alice Project",
      projectType: "AUDIO",
      width: 1080,
      height: 1080,
      fps: 30,
      aspectRatio: "1:1",
      documentJson: "{}",
      localUpdatedAtMs: 1700000000000,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(ALICE_UID).collection("presets").doc("alice_preset").set({
      userId: ALICE_UID,
      name: "Warm Film",
      category: "COLOR_GRADE",
      configJson: "{\"temp\":0.2}",
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("alice_proj").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("presets").doc("alice_preset").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("alice_proj").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile and presets enforce schema bounds and future timestamp denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Creator",
      email: "alice@example.com",
      preferredTheme: "DARK",
      defaultExportQuality: "HIGH",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("presets").doc("lut_1").set({
      userId: ALICE_UID,
      name: "Cyan Teal Grade",
      category: "COLOR_GRADE",
      configJson: "{\"contrast\":1.15}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("presets").doc("lut_future").set({
      userId: ALICE_UID,
      name: "Future LUT",
      category: "COLOR_GRADE",
      configJson: "{}",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
