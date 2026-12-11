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

test("Unauthenticated user: cannot read or write user stats or scores", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scores").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      highScore: 500,
      gamesPlayed: 1,
      totalLinesCleared: 3,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated owner: valid UserStats create, partial update, and ScoreRecord create/list/delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      highScore: 1200,
      gamesPlayed: 1,
      totalLinesCleared: 5,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highScore: 2400,
      gamesPlayed: 2,
      totalLinesCleared: 11,
      updatedAt: updated,
    })
  );

  // Add score record matching Kotlin payload (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_1").set({
      userId: ALICE_UID,
      score: 2400,
      linesCleared: 6,
      maxCombo: 3,
      blocksPlaced: 24,
      highScoreRecord: true,
      createdAt: updated,
    })
  );

  // List scores ordered by score desc (matches Kotlin repository query)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores")
      .orderBy("score", "desc")
      .limit(50)
      .get()
  );

  // Delete score record succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_1").delete()
  );
});

test("Security bounds: rejects cross-user access, ghost fields, immutable mutation, future timestamps, and score updates", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      highScore: 900,
      gamesPlayed: 2,
      totalLinesCleared: 4,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("users").doc(BOB_UID).collection("scores").doc("bob_s1").set({
      userId: BOB_UID,
      score: 900,
      linesCleared: 4,
      maxCombo: 2,
      blocksPlaced: 12,
      highScoreRecord: true,
      createdAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cross-user isolation
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("scores").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("scores").doc("bob_s1").delete());

  // Shadow/ghost field & @DocumentId `id` rejection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_bad_id").set({
      id: "score_bad_id",
      userId: ALICE_UID,
      score: 500,
      linesCleared: 2,
      maxCombo: 1,
      blocksPlaced: 8,
      highScoreRecord: false,
      createdAt: created,
    })
  );

  // Future timestamp rejection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_future").set({
      userId: ALICE_UID,
      score: 500,
      linesCleared: 2,
      maxCombo: 1,
      blocksPlaced: 8,
      highScoreRecord: false,
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // ScoreRecord updates are forbidden (immutable history)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_ok").set({
      userId: ALICE_UID,
      score: 500,
      linesCleared: 2,
      maxCombo: 1,
      blocksPlaced: 8,
      highScoreRecord: false,
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("score_ok").update({
      score: 999999,
    })
  );
});
