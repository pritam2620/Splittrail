const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated users cannot read or write any SplitTrail collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("groups").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personal_expenses")
      .get()
  );
});

test("User profile and personal expenses enforce owner-only isolation and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      defaultCurrency: "USD",
      monthlyBudgetCents: 150000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user profile read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Personal expense create & partial update (without @DocumentId id field)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personal_expenses")
      .doc("exp_1")
      .set({
        userId: ALICE_UID,
        title: "Coffee",
        merchant: "Blue Bottle",
        amountCents: 650,
        category: "FOOD",
        occurredAtMillis: Date.now() - 5000,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personal_expenses")
      .doc("exp_1")
      .update({
        amountCents: 725,
        notes: "Oat latte",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject ghost field / shadow update and cross-user access
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personal_expenses")
      .doc("exp_1")
      .update({
        createdAt: new Date(Date.now() - 200),
        updatedAt: new Date(Date.now() - 200),
      })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("personal_expenses")
      .get()
  );
});

test("Shared group expenses support ALL and SELECTED splitting and enforce memberUids query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("trip_kyoto")
      .set({
        name: "Kyoto Trip",
        currency: "USD",
        tripMode: true,
        inviteCode: "KYOTO9",
        createdBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        members: [
          { id: ALICE_UID, name: "Alice", linkedUid: ALICE_UID },
          { id: BOB_UID, name: "Bob", linkedUid: BOB_UID },
          { id: "local_maya", name: "Maya", linkedUid: "" },
        ],
        createdAt: now,
        updatedAt: now,
      })
  );

  // Selected-member expense with OpenStreetMap coordinates
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("trip_kyoto")
      .collection("expenses")
      .doc("gexp_1")
      .set({
        groupId: "trip_kyoto",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: ALICE_UID,
        title: "Shinkansen Tickets",
        merchant: "JR Central",
        amountCents: 18000,
        category: "TRANSPORT",
        paidByMemberId: ALICE_UID,
        splitScope: "SELECTED",
        splitType: "EQUAL",
        participantIds: [ALICE_UID, BOB_UID],
        splits: {
          [ALICE_UID]: 9000,
          [BOB_UID]: 9000,
        },
        latitude: 34.9858,
        longitude: 135.7588,
        locationLabel: "Kyoto Station",
        occurredAtMillis: Date.now() - 5000,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Settlement record
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("trip_kyoto")
      .collection("settlements")
      .doc("settle_1")
      .set({
        groupId: "trip_kyoto",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: BOB_UID,
        fromMemberId: BOB_UID,
        toMemberId: ALICE_UID,
        amountCents: 9000,
        settledAtMillis: Date.now() - 1000,
        createdAt: now,
      })
  );

  // Filtered member queries succeed
  await assertSucceeds(
    bobDb
      .collection("groups")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("trip_kyoto")
      .collection("expenses")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Unfiltered query or non-member access fails; filtered query for non-member leaks 0 docs
  await assertFails(aliceDb.collection("groups").get());
  await assertFails(charlieDb.collection("groups").doc("trip_kyoto").get());
  const charlieGroups = await assertSucceeds(
    charlieDb
      .collection("groups")
      .where("memberUids", "array-contains", CHARLIE_UID)
      .get()
  );
  assert.equal(charlieGroups.size, 0);
  await assertFails(
    charlieDb
      .collection("groups")
      .doc("trip_kyoto")
      .collection("expenses")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
});

test("Group fund_contributions and fund-paid expenses enforce member isolation and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("apt_4b")
      .set({
        name: "Apartment 4B",
        currency: "USD",
        tripMode: false,
        inviteCode: "APT4B9",
        createdBy: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        members: [
          { id: ALICE_UID, name: "Alice", linkedUid: ALICE_UID },
          { id: BOB_UID, name: "Bob", linkedUid: BOB_UID },
        ],
        createdAt: now,
        updatedAt: now,
      })
  );

  // Valid fund deposit create & partial update
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .doc("fund_1")
      .set({
        groupId: "apt_4b",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: ALICE_UID,
        memberId: ALICE_UID,
        amountCents: 20000,
        note: "December pool",
        contributedAtMillis: Date.now() - 5000,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .doc("fund_1")
      .update({
        amountCents: 25000,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Filtered list succeeds; unfiltered and non-member access fails
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    charlieDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .get()
  );
  await assertFails(
    charlieDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .doc("fund_1")
      .get()
  );
  const charlieFunds = await assertSucceeds(
    charlieDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .where("memberUids", "array-contains", CHARLIE_UID)
      .get()
  );
  assert.equal(charlieFunds.size, 0);
  await assertFails(
    aliceDb
      .collection("groups")
      .doc("apt_4b")
      .collection("fund_contributions")
      .doc("fund_bad")
      .set({
        groupId: "apt_4b",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: ALICE_UID,
        memberId: ALICE_UID,
        amountCents: 0,
        contributedAtMillis: Date.now() - 5000,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Fund-paid + shortfall expense create
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("apt_4b")
      .collection("expenses")
      .doc("gexp_fund")
      .set({
        groupId: "apt_4b",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: ALICE_UID,
        title: "Groceries",
        merchant: "Whole Foods",
        amountCents: 30000,
        category: "GROCERIES",
        paidByMemberId: BOB_UID,
        paymentSource: "FUND_PLUS_MEMBER",
        fundPaidCents: 25000,
        splitScope: "ALL",
        splitType: "EQUAL",
        participantIds: [ALICE_UID, BOB_UID],
        splits: {
          [ALICE_UID]: 15000,
          [BOB_UID]: 15000,
        },
        occurredAtMillis: Date.now() - 1000,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject invalid fundPaidCents > amountCents
  await assertFails(
    aliceDb
      .collection("groups")
      .doc("apt_4b")
      .collection("expenses")
      .doc("gexp_fund_bad")
      .set({
        groupId: "apt_4b",
        memberUids: [ALICE_UID, BOB_UID],
        createdBy: ALICE_UID,
        title: "Invalid",
        merchant: "Store",
        amountCents: 1000,
        category: "OTHER",
        paidByMemberId: "GROUP_FUND",
        paymentSource: "FUND",
        fundPaidCents: 5000,
        splitScope: "ALL",
        splitType: "EQUAL",
        participantIds: [ALICE_UID, BOB_UID],
        splits: { [ALICE_UID]: 500, [BOB_UID]: 500 },
        occurredAtMillis: Date.now() - 1000,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Members and creators can leave groups and owners can remove groups", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("groups").doc("trip_leave").set({
      name: "Weekend Escape",
      currency: "USD",
      tripMode: false,
      inviteCode: "LEAVE1",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      members: [
        { id: ALICE_UID, name: "Alice", linkedUid: ALICE_UID },
        { id: BOB_UID, name: "Bob", linkedUid: BOB_UID },
        { id: CHARLIE_UID, name: "Charlie", linkedUid: CHARLIE_UID },
      ],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("group_invites").doc("LEAVE1").set({
      groupId: "trip_leave",
      groupName: "Weekend Escape",
      createdBy: ALICE_UID,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("trip_leave")
      .collection("settlements")
      .doc("settle_leave")
      .set({
        groupId: "trip_leave",
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        createdBy: ALICE_UID,
        fromMemberId: BOB_UID,
        toMemberId: ALICE_UID,
        amountCents: 1000,
        settledAtMillis: Date.now() - 1000,
        createdAt: now,
      })
  );

  // Non-creator cannot delete the group
  await assertFails(bobDb.collection("groups").doc("trip_leave").delete());

  // Non-creator Charlie cannot remove Bob while leaving
  await assertFails(
    charlieDb.collection("groups").doc("trip_leave").update({
      memberUids: [ALICE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-creator Charlie can leave cleanly
  await assertSucceeds(
    charlieDb.collection("groups").doc("trip_leave").update({
      memberUids: [ALICE_UID, BOB_UID],
      members: [
        { id: ALICE_UID, name: "Alice", linkedUid: ALICE_UID },
        { id: BOB_UID, name: "Bob", linkedUid: BOB_UID },
      ],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Creator Alice can leave multi-member group by transferring createdBy to Bob
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("trip_leave")
      .collection("settlements")
      .doc("settle_leave")
      .update({
        memberUids: [BOB_UID],
      })
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("trip_leave").update({
      createdBy: BOB_UID,
      memberUids: [BOB_UID],
      members: [{ id: BOB_UID, name: "Bob", linkedUid: BOB_UID }],
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Bob is now owner and can delete settlement, invite, and group
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("trip_leave")
      .collection("settlements")
      .doc("settle_leave")
      .delete()
  );
  await assertSucceeds(bobDb.collection("group_invites").doc("LEAVE1").delete());
  await assertSucceeds(bobDb.collection("groups").doc("trip_leave").delete());
});


