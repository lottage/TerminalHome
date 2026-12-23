const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "xray-analyze";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    displayName: "Ada Lovelace",
    email: "ada@example.com",
    dailyRequestLimit: 100,
    requestsToday: 0,
    totalRequests: 0,
    totalEstimatedTokens: 0,
    lastQuotaDay: "2026-12-22",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: cannot read or write user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
});

test("Authenticated owner: valid Kotlin create, read, partial updates, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(ref.set(validProfile(ALICE_UID)));
  await assertSucceeds(ref.get());

  // Usage increment partial update (mirrors UserUsageRepository.recordAiRequest)
  await assertSucceeds(
    ref.update({
      requestsToday: 1,
      totalRequests: 1,
      totalEstimatedTokens: 420,
      lastQuotaDay: "2026-12-22",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Daily quota cap partial update (mirrors UserUsageRepository.updateDailyLimit)
  await assertSucceeds(
    ref.update({
      dailyRequestLimit: 250,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Authenticated user: cannot list users or access another user's profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));

  // Listing /users is denied
  await assertFails(aliceDb.collection("users").get());
  // Cross-user read/update/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      dailyRequestLimit: 500,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
});

test("Rejects ghost fields, out-of-range limits, immutable mutations, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID);

  // Ghost field rejected
  await assertFails(ref.set({ ...validProfile(ALICE_UID), isAdmin: true }));

  // Out-of-range dailyRequestLimit rejected
  await assertFails(ref.set({ ...validProfile(ALICE_UID), dailyRequestLimit: 0 }));
  await assertFails(ref.set({ ...validProfile(ALICE_UID), dailyRequestLimit: 99999 }));

  // Future timestamp rejected
  await assertFails(ref.set(validProfile(ALICE_UID, new Date(Date.now() + 60000))));

  // Valid create
  await assertSucceeds(ref.set(validProfile(ALICE_UID)));

  // Immutable userId & createdAt mutations rejected
  await assertFails(ref.update({ userId: BOB_UID, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Default deny: unknown collections are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("secrets").doc("x").set({ value: 1 }));
  await assertFails(aliceDb.collection("secrets").doc("x").get());
});
