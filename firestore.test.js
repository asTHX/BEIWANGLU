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

function buildValidMemoPayload(userId, nowDate = new Date()) {
  return {
    userId,
    title: "高等数学期中复习",
    plainContent: "完成第三章习题与错题整理",
    styleSpansJson: "[]",
    imageUrisJson: "[]",
    category: "考试复习",
    deadlineMillis: 1793000000000,
    reminderMillis: 1792990000000,
    isCompleted: false,
    isPinnedToNotification: true,
    priority: 2,
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

test("Unauthenticated user: cannot read or create memos", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memos").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memos")
      .doc("memo_1")
      .set(buildValidMemoPayload(ALICE_UID))
  );
});

test("Authenticated user: can create, read, list, update, and delete own memo", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memoRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memos")
    .doc("memo_1");

  const initialPayload = buildValidMemoPayload(ALICE_UID);
  await assertSucceeds(memoRef.set(initialPayload));
  await assertSucceeds(memoRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memos").get()
  );

  // Action 1: Toggle completion status
  await assertSucceeds(
    memoRef.update({
      isCompleted: true,
      updatedAt: new Date(),
    })
  );

  await assertSucceeds(memoRef.delete());
});

test("Authenticated user: cannot read, update, or delete another user's memo", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceMemoRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memos")
    .doc("memo_alice");
  await assertSucceeds(aliceMemoRef.set(buildValidMemoPayload(ALICE_UID)));

  const bobTargetRef = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memos")
    .doc("memo_alice");
  await assertFails(bobTargetRef.get());
  await assertFails(
    bobTargetRef.update({
      isCompleted: true,
      updatedAt: new Date(),
    })
  );
  await assertFails(bobTargetRef.delete());
});

test("Shadow Update & Spoofing: rejects extra ghost fields or mismatched userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memoRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memos")
    .doc("memo_bad");

  // Spoofed userId
  await assertFails(memoRef.set(buildValidMemoPayload(BOB_UID)));

  // Ghost field injection
  await assertFails(
    memoRef.set({
      ...buildValidMemoPayload(ALICE_UID),
      isAdmin: true,
    })
  );
});
