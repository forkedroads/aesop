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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStoryPayload(uid, createdAt = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    title: "The Golden Park Adventure",
    body: "Once upon a time in Kelley Park, a little explorer chased shimmering bubbles.",
    summary: "A joyful afternoon chasing bubbles at the park.",
    chapters: ["Chapter 1: Park arrival", "Chapter 2: Bubble chase", "Chapter 3: Cozy sunset"],
    approvedDescriptions: ["Child smiling in sunlit park", "Soap bubbles floating", "Warm sunset bench"],
    placeNames: ["Kelley Park, San Jose", "Kelley Park, San Jose", "Kelley Park, San Jose"],
    ageBand: "6-7",
    tone: "EXCITING",
    length: "SHORT_2_MIN",
    voice: "Sulafat",
    accent: "EN_US",
    status: "text_ready",
    sentItems: ["3 text descriptions", "Place: Kelley Park, San Jose", "Age 6-7, Exciting, Short"],
    neverSentItems: ["Original photos", "Exact GPS coordinates", "Exact timestamps", "Names"],
    mapsGroundingUsed: false,
    photoCount: 3,
    durationSeconds: 0,
    createdAt,
    updatedAt: createdAt,
  };
}

function validPrefsPayload(uid, createdAt = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    ageBand: "6-7",
    tone: "EXCITING",
    length: "SHORT_2_MIN",
    voice: "Sulafat",
    accent: "EN_US",
    playbackSpeed: "NORMAL",
    includeMonthYear: false,
    createdAt,
    updatedAt: createdAt,
  };
}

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

test("Unauthenticated user cannot read or write stories or preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("stories").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").set(validStoryPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("default").set(validPrefsPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, update status, and delete own story", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const storiesCol = aliceDb.collection("users").doc(ALICE_UID).collection("stories");

  await assertSucceeds(storiesCol.doc("story_1").set(validStoryPayload(ALICE_UID)));
  await assertSucceeds(storiesCol.get());
  await assertSucceeds(
    storiesCol.doc("story_1").update({
      status: "ready",
      durationSeconds: 118,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(storiesCol.doc("story_1").delete());
});

test("Rejects @DocumentId id key, ghost fields, future timestamps, and immutable createdAt tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const storiesCol = aliceDb.collection("users").doc(ALICE_UID).collection("stories");

  const withId = { ...validStoryPayload(ALICE_UID), id: "story_bad" };
  await assertFails(storiesCol.doc("story_bad").set(withId));

  const withGhost = { ...validStoryPayload(ALICE_UID), adminOverride: true };
  await assertFails(storiesCol.doc("story_ghost").set(withGhost));

  const futureTime = new Date(Date.now() + 60000);
  await assertFails(storiesCol.doc("story_future").set(validStoryPayload(ALICE_UID, futureTime)));

  await assertSucceeds(storiesCol.doc("story_1").set(validStoryPayload(ALICE_UID)));
  await assertFails(
    storiesCol.doc("story_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from reading, writing, or deleting Alice's stories and preferences", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").set(validStoryPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("preferences").doc("default").set(validPrefsPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("stories").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").update({
      status: "failed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("default").get());
});

test("Authenticated owner can save and update preferences", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const prefDoc = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("default");

  await assertSucceeds(prefDoc.set(validPrefsPayload(ALICE_UID)));
  await assertSucceeds(
    prefDoc.update({
      tone: "BEDTIME",
      playbackSpeed: "SLOW",
      includeMonthYear: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
