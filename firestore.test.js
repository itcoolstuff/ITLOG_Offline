const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_it_phifa";
const BOB_UID = "bob_other_user";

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

function buildWorkLogPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    rawText: "Requisition 3 batterie UPS @department:FINANCE @ISSUE:REAL EMERGENCY @BOSS PHARAH",
    summary: "Requisition 3 batterie UPS",
    dateKey: "2026-12-02",
    monthKey: "2026-12",
    department: "FINANCE",
    issueType: "REAL_EMERGENCY",
    peopleTags: ["BOSS PHARAH"],
    customTags: [],
    status: "DONE",
    effortMinutes: 30,
    reminderRequested: false,
    reminderAddedToCalendar: false,
    source: "CHAT",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildColleaguePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "Boss Pharah",
    mentionKey: "BOSS PHARAH",
    role: "Manager",
    roles: ["Manager", "Approver"],
    department: "MANAGEMENT",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildNamedOrgPayload(uid, name, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: cannot read or write work_logs, people, departments, or roles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/work_logs`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/work_logs`).doc("log_1").set(buildWorkLogPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/people`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/people`).doc("person_1").set(buildColleaguePayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/departments`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/roles`).get());
});

test("Cross-user isolation: Bob cannot read or write Alice's collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/work_logs`).doc("log_1").set(buildWorkLogPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/people`).doc("person_1").set(buildColleaguePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/departments`).doc("dept_1").set(buildNamedOrgPayload(ALICE_UID, "FINANCE"))
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/roles`).doc("role_1").set(buildNamedOrgPayload(ALICE_UID, "Manager"))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/work_logs`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/work_logs`).doc("log_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/work_logs`).doc("log_1").update({ summary: "Hijacked" })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/work_logs`).doc("log_1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/people`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/departments`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/roles`).get());
});

test("Owner work_logs: create, list, partial update, and delete succeed; invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection(`users/${ALICE_UID}/work_logs`);

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("log_1").set(buildWorkLogPayload(ALICE_UID)));

  await assertSucceeds(
    col.doc("log_1").update({
      summary: "Requisition 3 UPS batteries (approved)",
      issueType: "MANUFACTURED_EMERGENCY",
      effortMinutes: 45,
      reminderRequested: true,
      reminderText: "Follow up tomorrow 9am",
      reminderAddedToCalendar: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    col.doc("log_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    col.doc("log_2").set(buildWorkLogPayload(ALICE_UID, { id: "log_2" }))
  );
  await assertFails(
    col.doc("log_3").set(buildWorkLogPayload(ALICE_UID, { issueType: "FAKE_TYPE" }))
  );

  await assertSucceeds(col.doc("log_1").delete());
});

test("Owner people, departments, and roles: multi-role linking & validation succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const peopleCol = aliceDb.collection(`users/${ALICE_UID}/people`);
  const deptsCol = aliceDb.collection(`users/${ALICE_UID}/departments`);
  const rolesCol = aliceDb.collection(`users/${ALICE_UID}/roles`);

  await assertSucceeds(deptsCol.get());
  await assertSucceeds(rolesCol.get());

  await assertSucceeds(
    deptsCol.doc("dept_fin").set(buildNamedOrgPayload(ALICE_UID, "FINANCE", { description: "Accounting & procurement" }))
  );
  await assertSucceeds(
    rolesCol.doc("role_mgr").set(buildNamedOrgPayload(ALICE_UID, "Manager"))
  );

  await assertSucceeds(
    peopleCol.doc("person_1").set(buildColleaguePayload(ALICE_UID, { notes: "Approves IT purchases" }))
  );

  await assertSucceeds(
    peopleCol.doc("person_1").update({
      role: "IT Director",
      roles: ["IT Director", "Manager", "Budget Owner"],
      department: "EXECUTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    peopleCol.doc("person_2").set(buildColleaguePayload(ALICE_UID, { id: "person_2" }))
  );
  await assertFails(
    deptsCol.doc("dept_bad").set(buildNamedOrgPayload(BOB_UID, "SPOOFED"))
  );

  await assertSucceeds(peopleCol.doc("person_1").delete());
  await assertSucceeds(deptsCol.doc("dept_fin").delete());
  await assertSucceeds(rolesCol.doc("role_mgr").delete());
});
