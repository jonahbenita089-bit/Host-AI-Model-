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

test("Unauthenticated users cannot read or write any collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb
      .collection("feedPosts")
      .where("isActive", "==", true)
      .where("isRemoved", "==", false)
      .get()
  );
  await assertFails(unauthDb.collection("models").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("User profiles and downloadModel batch match Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      phoneNumber: "",
      photoUrl: "",
      bio: "Building & hosting AI web apps",
      createdAt: new Date(Date.now() - 1000),
      cloudStorageUsedBytes: 0,
      cloudStorageLimitBytes: 2147483648000,
      postsCount: 0,
      darkThemeOverride: "system",
      notificationsEnabled: true,
    })
  );

  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      photoUrl: "",
      bio: "Building & hosting AI web apps",
      postsCount: 0,
      followersCount: 0,
      followingCount: 0,
    })
  );

  // Batch downloadModel payload matching HostAiRepository.downloadModel
  const batch = aliceDb.batch();
  const modelRef = aliceDb.collection("models").doc("model_qwen4");
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  batch.set(modelRef, {
    userId: ALICE_UID,
    name: "huihui-ai/Huihui-Qwen4-35B-A3B-abliterated",
    type: "LLM",
    size: "4.6 GB",
    sizeBytes: 4939212390,
    source: "Hugging Face",
    sourceUrl: "https://huggingface.co/huihui-ai/Huihui-Qwen4-35B-A3B-abliterated",
    downloadUrl: "https://huggingface.co/huihui-ai/Huihui-Qwen4-35B-A3B-abliterated",
    status: "completed",
    createdAt: new Date(Date.now() - 1000),
    version: "1.0.0",
    checksum: "sha256:abc123",
    description: "Downloaded from Hugging Face",
  });
  batch.update(userRef, { cloudStorageUsedBytes: 4939212390 });
  await assertSucceeds(batch.commit());

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).set({ userId: ALICE_UID }));
});

test("Legacy user profile missing userId can be repaired safely", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).set({
      displayName: "Legacy Alice",
      cloudStorageUsedBytes: 0,
      cloudStorageLimitBytes: 2147483648000,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        userId: ALICE_UID,
        displayName: "Legacy Alice",
        cloudStorageUsedBytes: 0,
        cloudStorageLimitBytes: 2147483648000,
      },
      { merge: true }
    )
  );
});

test("Models, Projects, HostedApps, ApiKeys, Blocked are strictly owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("models").doc("model_1").set({
      userId: ALICE_UID,
      name: "Llama-3-8B",
      type: "LLM",
      size: "4.2 GB",
      sizeBytes: 4509715660,
      source: "Hugging Face",
      status: "completed",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection("models").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("blocked").get());
  await assertFails(aliceDb.collection("models").get());
  await assertFails(bobDb.collection("models").doc("model_1").get());
  await assertFails(bobDb.collection("models").doc("model_1").delete());
});

test("FeedPosts allow public discovery for active posts and safe counter updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("feedPosts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      webAppId: "app_1",
      projectId: "proj_1",
      title: "My LLM Playground",
      description: "Chat with Llama-3",
      tags: ["llm", "chat"],
      category: "Chatbot",
      webAppUrl: "https://my-llm.hostaimodel.app",
      allowClone: true,
      allowUse: true,
      isActive: true,
      isRemoved: false,
      viewCount: 0,
      cloneCount: 0,
      favoriteCount: 0,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("feedPosts").where("isActive", "==", true).where("isRemoved", "==", false).get()
  );
  await assertSucceeds(
    bobDb.collection("feedPosts").doc("post_1").update({ favoriteCount: 1 })
  );
  await assertFails(
    bobDb.collection("feedPosts").doc("post_1").update({ title: "Hijacked" })
  );
  await assertFails(
    bobDb.collection("feedPosts").doc("post_1").delete()
  );
});
