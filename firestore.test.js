const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HOST_UID = "host_alice_123";
const RESPONDER_UID = "resp_bob_456";
const OUTSIDER_UID = "outsider_carol_789";
const ROOM_CODE = "QP7K9M";
const QUESTION_ID = "q_1001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauthDb.collection("rooms").where("hostId", "==", HOST_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(HOST_UID).set({
      userId: HOST_UID,
      displayName: "Alice",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    unauthDb.collection("rooms").doc(ROOM_CODE).set({
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Lunch Vote",
      joinCode: ROOM_CODE,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile isolation and valid writes", async () => {
  const aliceDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(RESPONDER_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(HOST_UID).set({
      userId: HOST_UID,
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update displayName while preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(HOST_UID).update({
      displayName: "Alice Host",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write must fail
  await assertFails(bobDb.collection("users").doc(HOST_UID).get());
  await assertFails(
    bobDb.collection("users").doc(HOST_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field
  await assertFails(
    bobDb.collection("users").doc(RESPONDER_UID).set({
      userId: RESPONDER_UID,
      displayName: "Bob",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Host creates room, broadcasts question, and observes responses with scoped queries", async () => {
  const aliceDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(RESPONDER_UID).firestore();
  const carolDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const t0 = pastDate(10000);

  // 1. Host creates room (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set({
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Friday Pizza",
      joinCode: ROOM_CODE,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Reject invalid room code or spoofed hostId or extra id field
  await assertFails(
    bobDb.collection("rooms").doc("BAD123").set({
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Spoof",
      joinCode: "BAD123",
      createdAt: t0,
      updatedAt: t0,
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("AB12CD").set({
      id: "AB12CD",
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Extra Id",
      joinCode: "AB12CD",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Scoped list query succeeds for Host; unfiltered list query fails
  await assertSucceeds(aliceDb.collection("rooms").where("hostId", "==", HOST_UID).get());
  await assertFails(aliceDb.collection("rooms").get());
  await assertFails(bobDb.collection("rooms").where("hostId", "==", HOST_UID).get());

  // 2. Responder joins room (members doc + user joinedRooms doc)
  const t1 = pastDate(8000);
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("members").doc(RESPONDER_UID).set({
      roomId: ROOM_CODE,
      hostId: HOST_UID,
      userId: RESPONDER_UID,
      displayName: "Bob",
      joinedAt: t1,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(RESPONDER_UID).collection("joinedRooms").doc(ROOM_CODE).set({
      userId: RESPONDER_UID,
      roomId: ROOM_CODE,
      roomName: "Friday Pizza",
      hostId: HOST_UID,
      hostName: "Alice",
      joinedAt: t1,
    })
  );

  // Host can list members using hostId filter; responder cannot list all members
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("members").where("hostId", "==", HOST_UID).get()
  );
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("members").get()
  );

  // Responder can list their own joinedRooms
  await assertSucceeds(bobDb.collection("users").doc(RESPONDER_UID).collection("joinedRooms").get());
  await assertFails(carolDb.collection("users").doc(RESPONDER_UID).collection("joinedRooms").get());

  // 3. Host asks a question and updates activeQuestion fields on room
  const t2 = pastDate(6000);
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc(QUESTION_ID).set({
      roomId: ROOM_CODE,
      hostId: HOST_UID,
      prompt: "Should we order extra pepperoni?",
      status: "open",
      createdAt: t2,
      updatedAt: t2,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      activeQuestionId: QUESTION_ID,
      activeQuestionPrompt: "Should we order extra pepperoni?",
      activeQuestionStatus: "open",
      activeQuestionCreatedAt: t2,
      updatedAt: t2,
    })
  );

  // Non-host cannot create questions or update room
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc("q_fake").set({
      roomId: ROOM_CODE,
      hostId: RESPONDER_UID,
      prompt: "Fake",
      status: "open",
      createdAt: t2,
      updatedAt: t2,
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      activeQuestionPrompt: "Hijacked",
      updatedAt: t2,
    })
  );

  // 4. Responder observes room doc (get) and submits Yes/No/Maybe response
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).get());
  const t3 = pastDate(4000);
  const bobRespRef = bobDb
    .collection("rooms").doc(ROOM_CODE)
    .collection("questions").doc(QUESTION_ID)
    .collection("responses").doc(RESPONDER_UID);

  await assertSucceeds(
    bobRespRef.set({
      roomId: ROOM_CODE,
      questionId: QUESTION_ID,
      hostId: HOST_UID,
      responderId: RESPONDER_UID,
      responderName: "Bob",
      choice: "yes",
      createdAt: t3,
      updatedAt: t3,
    })
  );

  // Responder updates vote to maybe
  await assertSucceeds(
    bobRespRef.update({
      choice: "maybe",
      responderName: "Bob",
      updatedAt: pastDate(2000),
    })
  );

  // Invalid choice must fail
  await assertFails(
    bobRespRef.update({
      choice: "definitely",
      responderName: "Bob",
      updatedAt: pastDate(1500),
    })
  );

  // Outsider who has NOT joined room cannot submit response
  await assertFails(
    carolDb
      .collection("rooms").doc(ROOM_CODE)
      .collection("questions").doc(QUESTION_ID)
      .collection("responses").doc(OUTSIDER_UID)
      .set({
        roomId: ROOM_CODE,
        questionId: QUESTION_ID,
        hostId: HOST_UID,
        responderId: OUTSIDER_UID,
        responderName: "Carol",
        choice: "no",
        createdAt: t3,
        updatedAt: t3,
      })
  );

  // Host can list responses with hostId filter; responder cannot list all responses
  await assertSucceeds(
    aliceDb
      .collection("rooms").doc(ROOM_CODE)
      .collection("questions").doc(QUESTION_ID)
      .collection("responses")
      .where("hostId", "==", HOST_UID)
      .get()
  );
  await assertFails(
    bobDb
      .collection("rooms").doc(ROOM_CODE)
      .collection("questions").doc(QUESTION_ID)
      .collection("responses")
      .get()
  );

  // 5. Host closes poll; voting afterwards must fail & reopening is locked
  const t4 = pastDate(1000);
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc(QUESTION_ID).update({
      status: "closed",
      updatedAt: t4,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      activeQuestionStatus: "closed",
      updatedAt: t4,
    })
  );

  await assertFails(
    bobRespRef.update({
      choice: "no",
      responderName: "Bob",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc(QUESTION_ID).update({
      status: "open",
      updatedAt: pastDate(500),
    })
  );
});

test("Future timestamp tampering is rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const future = new Date(Date.now() + 60000);
  await assertFails(
    aliceDb.collection("users").doc(HOST_UID).set({
      userId: HOST_UID,
      displayName: "Alice",
      createdAt: future,
      updatedAt: future,
    })
  );
});

test("Host can delete previous questions and responses while responders cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(RESPONDER_UID).firestore();
  const t0 = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set({
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Lunch Poll",
      joinCode: ROOM_CODE,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("members").doc(RESPONDER_UID).set({
      roomId: ROOM_CODE,
      hostId: HOST_UID,
      userId: RESPONDER_UID,
      displayName: "Bob",
      joinedAt: t0,
    })
  );

  const qOldRef = aliceDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc("q_old");
  await assertSucceeds(
    qOldRef.set({
      roomId: ROOM_CODE,
      hostId: HOST_UID,
      prompt: "Old question?",
      status: "open",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  const bobRespRef = bobDb
    .collection("rooms").doc(ROOM_CODE)
    .collection("questions").doc("q_old")
    .collection("responses").doc(RESPONDER_UID);
  await assertSucceeds(
    bobRespRef.set({
      roomId: ROOM_CODE,
      questionId: "q_old",
      hostId: HOST_UID,
      responderId: RESPONDER_UID,
      responderName: "Bob",
      choice: "yes",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      activeQuestionId: "q_old",
      activeQuestionPrompt: "Old question?",
      activeQuestionStatus: "open",
      activeQuestionCreatedAt: t0,
      updatedAt: t0,
    })
  );

  // Responder cannot delete host's question
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("questions").doc("q_old").delete()
  );

  // Host can delete response, question, and clear activeQuestion fields
  await assertSucceeds(qOldRef.collection("responses").doc(RESPONDER_UID).delete());
  await assertSucceeds(qOldRef.delete());
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set({
      hostId: HOST_UID,
      hostName: "Alice",
      name: "Lunch Poll",
      joinCode: ROOM_CODE,
      createdAt: t0,
      updatedAt: pastDate(1000),
    })
  );
});
