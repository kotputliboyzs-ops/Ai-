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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any Aura collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.doc(`users/${ALICE_UID}`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/tasks/t1`).set({
      userId: ALICE_UID,
      title: "Bad",
      kind: "TASK",
      priority: "HIGH",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User profile create, partial update, shadow field denial, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Alice",
      language: "HINGLISH",
      personality: "CLASSIC",
      themeMode: "DARK",
      speechRate: 1.0,
      speechPitch: 1.0,
      voiceEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      language: "HINDI",
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).update({ displayName: "Hacked", updatedAt: now }));
  await assertFails(aliceDb.collection("users").get());
});

test("Messages, tasks, notes, events, expenses, memories, contacts, smartDevices, routines CRUD & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  // Message
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/messages/m1`).set({
      userId: ALICE_UID,
      role: "USER",
      text: "Kal subah 7 baje reminder laga do",
      language: "HINGLISH",
      hasAttachment: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/messages/m_bad`).set({
      id: "m_bad",
      userId: ALICE_UID,
      role: "USER",
      text: "Extra id field rejected",
      language: "ENGLISH",
      hasAttachment: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/messages/m_future`).set({
      userId: ALICE_UID,
      role: "USER",
      text: "Future timestamp rejected",
      language: "ENGLISH",
      hasAttachment: false,
      createdAt: future,
      updatedAt: future,
    })
  );

  // Task
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/t1`).set({
      userId: ALICE_UID,
      title: "Morning gym",
      kind: "REMINDER",
      priority: "HIGH",
      completed: false,
      dueAtMillis: Date.now() + 3600000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/t1`).update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).orderBy("createdAt", "desc").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).get());

  // Encrypted Note
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/notes/n1`).set({
      userId: ALICE_UID,
      title: "Private PINs",
      content: "CIPHERTEXT_BASE64",
      category: "Vault",
      locked: true,
      iv: "IV_BASE64",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Calendar Event
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/events/e1`).set({
      userId: ALICE_UID,
      title: "Product Review",
      location: "Studio A",
      startMillis: Date.now() + 3600000,
      endMillis: Date.now() + 7200000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Expense
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expenses/x1`).set({
      userId: ALICE_UID,
      title: "Dinner",
      amount: 450.5,
      currency: "INR",
      category: "Food",
      entryType: "EXPENSE",
      occurredAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/expenses/x_neg`).set({
      userId: ALICE_UID,
      title: "Negative",
      amount: -10,
      currency: "INR",
      category: "Food",
      entryType: "EXPENSE",
      occurredAtMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Memory
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/memories/mem1`).set({
      userId: ALICE_UID,
      memoryKey: "Coffee",
      memoryValue: "Iced Americano",
      category: "Preference",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Contact
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/contacts/c1`).set({
      userId: ALICE_UID,
      name: "Mom",
      phone: "+919876543210",
      relationship: "Family",
      emergency: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Smart Device
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/smartDevices/d1`).set({
      userId: ALICE_UID,
      name: "Living Room Light",
      room: "Living Room",
      deviceType: "LIGHT",
      powerOn: true,
      level: 80,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/smartDevices/d1`).update({
      powerOn: false,
      level: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Routine
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/routines/r1`).set({
      userId: ALICE_UID,
      name: "Good Morning",
      triggerPhrase: "good morning aura",
      scheduleLabel: "Daily 7:00 AM",
      actions: ["DAILY_BRIEF", "LIGHTS_ON", "VOLUME_70"],
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/routines/r_bad`).set({
      userId: ALICE_UID,
      name: "Too many",
      triggerPhrase: "boom",
      scheduleLabel: "Never",
      actions: [1, 2, 3],
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot list or delete Alice's data
  await assertFails(bobDb.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tasks/t1`).delete());
});
