const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const STRANGER_UID = "stranger_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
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

async function seedBootstrapSuperAdmin() {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@meadow.org",
      email_verified: true,
    })
    .firestore();

  const ts = pastDate(10000);
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Meadow Picnic Club",
    currencySymbol: "$",
    sharedKeyHash: "abcdef1234567890abcdef1234567890",
    sharedKeySalt: "salt12345678",
    superAdminUid: ALICE_UID,
    updatedByUid: ALICE_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("admin_accounts").doc("alice"), {
    accountKey: "alice",
    username: "alice",
    displayName: "Alice Meadow",
    email: "alice@meadow.org",
    role: "SUPER_ADMIN",
    passwordHash: "passhash1234567890abcdef12345678",
    passwordSalt: "psalt12345678",
    active: true,
    linkedUid: ALICE_UID,
    createdByUsername: "alice",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("admins").doc(ALICE_UID), {
    uid: ALICE_UID,
    accountKey: "alice",
    username: "alice",
    displayName: "Alice Meadow",
    email: "alice@meadow.org",
    role: "SUPER_ADMIN",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("activity_logs").doc("log_init"), {
    adminUid: ALICE_UID,
    adminUsername: "alice",
    actionType: "WORKSPACE_CREATED",
    entityType: "ADMIN",
    entityId: ALICE_UID,
    summary: "Initialized Picnic Planner workspace",
    details: "Super admin alice created workspace",
    createdAt: ts,
  });
  await assertSucceeds(batch.commit());
  return aliceDb;
}

test("Unauthenticated users are denied on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("settings").doc("shared_auth").get());
  await assertFails(unauthDb.collection("admin_accounts").get());
  await assertFails(unauthDb.collection("admins").get());
  await assertFails(unauthDb.collection("picnic_plans").get());
  await assertFails(unauthDb.collection("participants").get());
  await assertFails(unauthDb.collection("picnic_participants").get());
  await assertFails(unauthDb.collection("payments").get());
  await assertFails(unauthDb.collection("expenses").get());
  await assertFails(unauthDb.collection("activity_logs").get());
});

test("First-run Super Admin bootstrap succeeds and blocks duplicate workspace claim", async () => {
  await seedBootstrapSuperAdmin();

  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, {
      email: "stranger@example.com",
      email_verified: true,
    })
    .firestore();

  const ts = pastDate(2000);
  await assertFails(
    strangerDb.collection("settings").doc("shared_auth").set({
      workspaceName: "Hijacked",
      currencySymbol: "$",
      sharedKeyHash: "abcdef1234567890abcdef1234567890",
      sharedKeySalt: "salt12345678",
      superAdminUid: STRANGER_UID,
      updatedByUid: STRANGER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Stranger cannot self-escalate to admins/{uid}
  await assertFails(
    strangerDb.collection("admins").doc(STRANGER_UID).set({
      uid: STRANGER_UID,
      accountKey: "alice",
      username: "alice",
      displayName: "Fake",
      email: "stranger@example.com",
      role: "SUPER_ADMIN",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Non-admin authenticated user cannot read PII or write workspace records", async () => {
  await seedBootstrapSuperAdmin();

  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, {
      email: "stranger@example.com",
      email_verified: true,
    })
    .firestore();

  await assertFails(strangerDb.collection("admin_accounts").get());
  await assertFails(strangerDb.collection("participants").get());
  await assertFails(strangerDb.collection("payments").get());
  await assertFails(strangerDb.collection("expenses").get());
  await assertFails(strangerDb.collection("picnic_plans").get());
  await assertFails(strangerDb.collection("activity_logs").get());
});

test("Super Admin invites second admin who claims account cleanly without privilege escalation", async () => {
  const aliceDb = await seedBootstrapSuperAdmin();
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("admin_accounts").doc("bob").set({
      accountKey: "bob",
      username: "bob",
      displayName: "Bob Organizer",
      email: "bob@meadow.org",
      role: "ADMIN",
      passwordHash: "bobhash1234567890abcdef123456789",
      passwordSalt: "bsalt12345678",
      active: true,
      linkedUid: "",
      createdByUsername: "alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@meadow.org",
      email_verified: true,
    })
    .firestore();

  // Bob cannot escalate to SUPER_ADMIN during claim
  const badBatch = bobDb.batch();
  badBatch.update(bobDb.collection("admin_accounts").doc("bob"), {
    linkedUid: BOB_UID,
    updatedAt: pastDate(1000),
  });
  badBatch.set(bobDb.collection("admins").doc(BOB_UID), {
    uid: BOB_UID,
    accountKey: "bob",
    username: "bob",
    displayName: "Bob Organizer",
    email: "bob@meadow.org",
    role: "SUPER_ADMIN",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  await assertFails(badBatch.commit());

  // Bob claims with matching ADMIN role
  const claimTs = pastDate(1000);
  const goodBatch = bobDb.batch();
  goodBatch.update(bobDb.collection("admin_accounts").doc("bob"), {
    linkedUid: BOB_UID,
    updatedAt: claimTs,
  });
  goodBatch.set(bobDb.collection("admins").doc(BOB_UID), {
    uid: BOB_UID,
    accountKey: "bob",
    username: "bob",
    displayName: "Bob Organizer",
    email: "bob@meadow.org",
    role: "ADMIN",
    createdAt: claimTs,
    updatedAt: claimTs,
  });
  goodBatch.set(bobDb.collection("activity_logs").doc("log_bob_claim"), {
    adminUid: BOB_UID,
    adminUsername: "bob",
    actionType: "ADMIN_LOGIN",
    entityType: "ADMIN",
    entityId: BOB_UID,
    summary: "Admin bob signed in",
    details: "Linked Google account",
    createdAt: claimTs,
  });
  await assertSucceeds(goodBatch.commit());

  // Bob (ADMIN) can update own password, cannot update shared_auth
  await assertSucceeds(
    bobDb.collection("admin_accounts").doc("bob").update({
      passwordHash: "newhash1234567890abcdef123456789",
      passwordSalt: "newsalt12345678",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("settings").doc("shared_auth").update({
      sharedKeyHash: "hijacked1234567890abcdef123456789",
      updatedByUid: BOB_UID,
      updatedAt: pastDate(500),
    })
  );
});

test("Full CRUD parity for plans, participants, registrations, payments, expenses, and immutable logs", async () => {
  const aliceDb = await seedBootstrapSuperAdmin();
  const ts = pastDate(4000);

  // Create PicnicPlan (NO @DocumentId id field)
  await assertSucceeds(
    aliceDb.collection("picnic_plans").doc("plan_1").set({
      name: "Pine Grove Summer Picnic",
      destination: "Emerald Lake Park",
      picnicDate: "2026-07-18",
      startTime: "08:00 AM",
      returnTime: "06:00 PM",
      startingLocation: "Central Station Gate 2",
      transportationDetails: "Chartered 40-seat coach",
      estimatedBudget: 1200.0,
      perPersonContribution: 40.0,
      foodMenu: "Grilled wraps, fruit salad, lemonade",
      activities: "Kayaking, nature trail, frisbee",
      specialInstructions: "Bring sun hats and reusable bottles",
      description: "Annual meadow outing",
      status: "UPCOMING",
      archived: false,
      createdByUid: ALICE_UID,
      createdByUsername: "alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create Participant
  await assertSucceeds(
    aliceDb.collection("participants").doc("part_1").set({
      fullName: "Clara Bennett",
      phone: "555-0142",
      address: "14 Oak Lane",
      registrationDate: "2026-07-01",
      notes: "Vegetarian meal",
      archived: false,
      createdByUid: ALICE_UID,
      createdByUsername: "alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create PicnicParticipant registration
  await assertSucceeds(
    aliceDb.collection("picnic_participants").doc("reg_1").set({
      picnicPlanId: "plan_1",
      picnicPlanName: "Pine Grove Summer Picnic",
      participantId: "part_1",
      participantName: "Clara Bennett",
      registrationDate: "2026-07-01",
      amountPayable: 40.0,
      amountPaid: 0.0,
      remainingBalance: 40.0,
      paymentStatus: "PENDING",
      notes: "",
      active: true,
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Record Payment + update Registration in atomic batch
  const payTs = pastDate(2000);
  const payBatch = aliceDb.batch();
  payBatch.set(aliceDb.collection("payments").doc("pay_1"), {
    transactionCode: "TXN-20260701-001",
    picnicPlanId: "plan_1",
    picnicPlanName: "Pine Grove Summer Picnic",
    participantId: "part_1",
    participantName: "Clara Bennett",
    registrationId: "reg_1",
    amount: 300.0,
    paymentDate: "2026-07-02",
    method: "UPI",
    reference: "UPI-998811",
    description: "Advance contribution",
    overpaymentAuthorized: true,
    recordedByUid: ALICE_UID,
    recordedByUsername: "alice",
    voided: false,
    createdAt: payTs,
    updatedAt: payTs,
  });
  payBatch.update(aliceDb.collection("picnic_participants").doc("reg_1"), {
    amountPaid: 300.0,
    remainingBalance: 0.0,
    paymentStatus: "PAID",
    updatedAt: payTs,
  });
  await assertSucceeds(payBatch.commit());

  // Payment below minimum (300) must fail
  await assertFails(
    aliceDb.collection("payments").doc("pay_below_min").set({
      transactionCode: "TXN-LOW",
      picnicPlanId: "plan_1",
      picnicPlanName: "Pine Grove Summer Picnic",
      participantId: "part_1",
      participantName: "Clara Bennett",
      registrationId: "reg_1",
      amount: 250.0,
      paymentDate: "2026-07-02",
      method: "CASH",
      reference: "",
      description: "",
      overpaymentAuthorized: false,
      recordedByUid: ALICE_UID,
      recordedByUsername: "alice",
      voided: false,
      createdAt: payTs,
      updatedAt: payTs,
    })
  );

  // Negative payment must fail
  await assertFails(
    aliceDb.collection("payments").doc("pay_bad").set({
      transactionCode: "TXN-BAD",
      picnicPlanId: "plan_1",
      picnicPlanName: "Pine Grove Summer Picnic",
      participantId: "part_1",
      participantName: "Clara Bennett",
      registrationId: "reg_1",
      amount: -10.0,
      paymentDate: "2026-07-02",
      method: "CASH",
      reference: "",
      description: "",
      overpaymentAuthorized: false,
      recordedByUid: ALICE_UID,
      recordedByUsername: "alice",
      voided: false,
      createdAt: payTs,
      updatedAt: payTs,
    })
  );

  // Create Expense
  await assertSucceeds(
    aliceDb.collection("expenses").doc("exp_1").set({
      title: "Coach Bus Advance",
      category: "TRANSPORTATION",
      amount: 350.0,
      expenseDate: "2026-07-03",
      paidTo: "Greenline Coaches",
      description: "50% bus booking deposit",
      picnicPlanId: "plan_1",
      picnicPlanName: "Pine Grove Summer Picnic",
      addedByUid: ALICE_UID,
      addedByUsername: "alice",
      createdAt: payTs,
      updatedAt: payTs,
    })
  );

  // Ghost field & future timestamp & immutable log tampering must fail
  await assertFails(
    aliceDb.collection("picnic_plans").doc("plan_1").update({
      ghostField: "bad",
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceDb.collection("picnic_plans").doc("plan_1").update({
      name: "Future Plan",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("activity_logs").doc("log_init").update({
      summary: "Tampered log",
    })
  );
  await assertFails(
    aliceDb.collection("activity_logs").doc("log_init").delete()
  );
});

test("End-to-end app functions via dummy email IDs: email binding, case-insensitive claim, CRUD, and lifecycle", async () => {
  const SUPER_DUMMY_UID = "super_dummy_uid_001";
  const ADMIN_DUMMY_UID = "admin_dummy_uid_002";
  const WRONG_DUMMY_UID = "wrong_dummy_uid_003";

  const superDummyDb = testEnv
    .authenticatedContext(SUPER_DUMMY_UID, {
      email: "super.dummy@example.com",
      email_verified: true,
    })
    .firestore();

  const wrongDummyDb = testEnv
    .authenticatedContext(WRONG_DUMMY_UID, {
      email: "wrong.dummy@example.com",
      email_verified: true,
    })
    .firestore();

  // Mixed-case Google email token claiming lowercase admin.dummy@example.com invite
  const adminDummyDb = testEnv
    .authenticatedContext(ADMIN_DUMMY_UID, {
      email: "Admin.Dummy@Example.com",
      email_verified: true,
    })
    .firestore();

  // 1. Super Admin (super.dummy@example.com) initializes workspace
  const t0 = pastDate(20000);
  const initBatch = superDummyDb.batch();
  initBatch.set(superDummyDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Dummy Picnic Club",
    currencySymbol: "$",
    sharedKeyHash: "superkeyhash1234567890abcdef1234",
    sharedKeySalt: "supersalt1234",
    superAdminUid: SUPER_DUMMY_UID,
    updatedByUid: SUPER_DUMMY_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  initBatch.set(superDummyDb.collection("admin_accounts").doc("super_dummy"), {
    accountKey: "super_dummy",
    username: "super_dummy",
    displayName: "Super Dummy",
    email: "super.dummy@example.com",
    role: "SUPER_ADMIN",
    passwordHash: "superpasshash1234567890abcdef12",
    passwordSalt: "spasssalt1234",
    active: true,
    linkedUid: SUPER_DUMMY_UID,
    createdByUsername: "super_dummy",
    createdAt: t0,
    updatedAt: t0,
  });
  initBatch.set(superDummyDb.collection("admins").doc(SUPER_DUMMY_UID), {
    uid: SUPER_DUMMY_UID,
    accountKey: "super_dummy",
    username: "super_dummy",
    displayName: "Super Dummy",
    email: "super.dummy@example.com",
    role: "SUPER_ADMIN",
    createdAt: t0,
    updatedAt: t0,
  });
  initBatch.set(superDummyDb.collection("activity_logs").doc("log_dummy_init"), {
    adminUid: SUPER_DUMMY_UID,
    adminUsername: "super_dummy",
    actionType: "WORKSPACE_CREATED",
    entityType: "ADMIN",
    entityId: SUPER_DUMMY_UID,
    summary: "Workspace 'Dummy Picnic Club' initialized by super.dummy@example.com",
    details: "Bootstrap complete",
    createdAt: t0,
  });
  await assertSucceeds(initBatch.commit());

  // 2. Super Admin invites co-admin bound to dummy email admin.dummy@example.com
  const t1 = pastDate(15000);
  await assertSucceeds(
    superDummyDb.collection("admin_accounts").doc("dummy_organizer").set({
      accountKey: "dummy_organizer",
      username: "dummy_organizer",
      displayName: "Dummy Organizer",
      email: "admin.dummy@example.com",
      role: "ADMIN",
      passwordHash: "orghash1234567890abcdef123456789",
      passwordSalt: "orgsalt123456",
      active: true,
      linkedUid: "",
      createdByUsername: "super_dummy",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // 3. Mismatched dummy email (wrong.dummy@example.com) cannot claim admin.dummy@example.com account
  const tFail = pastDate(14000);
  const wrongBatch = wrongDummyDb.batch();
  wrongBatch.update(wrongDummyDb.collection("admin_accounts").doc("dummy_organizer"), {
    linkedUid: WRONG_DUMMY_UID,
    updatedAt: tFail,
  });
  wrongBatch.set(wrongDummyDb.collection("admins").doc(WRONG_DUMMY_UID), {
    uid: WRONG_DUMMY_UID,
    accountKey: "dummy_organizer",
    username: "dummy_organizer",
    displayName: "Dummy Organizer",
    email: "wrong.dummy@example.com",
    role: "ADMIN",
    createdAt: tFail,
    updatedAt: tFail,
  });
  await assertFails(wrongBatch.commit());
  await assertFails(wrongDummyDb.collection("participants").get());

  // 4. Matching dummy email (Admin.Dummy@Example.com) claims account case-insensitively
  const t2 = pastDate(12000);
  const claimBatch = adminDummyDb.batch();
  claimBatch.update(adminDummyDb.collection("admin_accounts").doc("dummy_organizer"), {
    linkedUid: ADMIN_DUMMY_UID,
    updatedAt: t2,
  });
  claimBatch.set(adminDummyDb.collection("admins").doc(ADMIN_DUMMY_UID), {
    uid: ADMIN_DUMMY_UID,
    accountKey: "dummy_organizer",
    username: "dummy_organizer",
    displayName: "Dummy Organizer",
    email: "admin.dummy@example.com",
    role: "ADMIN",
    createdAt: t2,
    updatedAt: t2,
  });
  claimBatch.set(adminDummyDb.collection("activity_logs").doc("log_dummy_claim"), {
    adminUid: ADMIN_DUMMY_UID,
    adminUsername: "dummy_organizer",
    actionType: "ADMIN_LOGIN",
    entityType: "ADMIN",
    entityId: ADMIN_DUMMY_UID,
    summary: "Admin dummy_organizer unlocked workspace",
    details: "Verified admin.dummy@example.com",
    createdAt: t2,
  });
  await assertSucceeds(claimBatch.commit());

  // 5. Dummy email admin executes full Picnic Plan, Participant, Payment, and Expense flows
  const t3 = pastDate(10000);
  await assertSucceeds(
    adminDummyDb.collection("picnic_plans").doc("dummy_plan_1").set({
      name: "Oakridge Spring Picnic",
      destination: "Oakridge Park",
      picnicDate: "2026-08-20",
      startTime: "09:00 AM",
      returnTime: "05:00 PM",
      startingLocation: "North Gate",
      transportationDetails: "Mini Coach",
      estimatedBudget: 500.0,
      perPersonContribution: 50.0,
      foodMenu: "Sandwiches, iced tea",
      activities: "Softball, trivia",
      specialInstructions: "Carry sunscreen",
      description: "Test picnic created by dummy email admin",
      status: "UPCOMING",
      archived: false,
      createdByUid: ADMIN_DUMMY_UID,
      createdByUsername: "dummy_organizer",
      createdAt: t3,
      updatedAt: t3,
    })
  );
  await assertSucceeds(
    adminDummyDb.collection("picnic_plans").doc("dummy_plan_1").update({
      status: "COMPLETED",
      updatedAt: pastDate(9500),
    })
  );

  await assertSucceeds(
    adminDummyDb.collection("participants").doc("dummy_part_1").set({
      fullName: "Nadia Reed",
      phone: "555-0190",
      address: "22 Pine Ave",
      registrationDate: "2026-08-01",
      notes: "Confirmed seat",
      archived: false,
      createdByUid: ADMIN_DUMMY_UID,
      createdByUsername: "dummy_organizer",
      createdAt: t3,
      updatedAt: t3,
    })
  );

  await assertSucceeds(
    adminDummyDb.collection("picnic_participants").doc("dummy_reg_1").set({
      picnicPlanId: "dummy_plan_1",
      picnicPlanName: "Oakridge Spring Picnic",
      participantId: "dummy_part_1",
      participantName: "Nadia Reed",
      registrationDate: "2026-08-01",
      amountPayable: 50.0,
      amountPaid: 0.0,
      remainingBalance: 50.0,
      paymentStatus: "PENDING",
      notes: "",
      active: true,
      createdByUid: ADMIN_DUMMY_UID,
      createdAt: t3,
      updatedAt: t3,
    })
  );

  // Partial payment + update to Paid + Expense CRUD
  const t4 = pastDate(8000);
  const payBatch = adminDummyDb.batch();
  payBatch.set(adminDummyDb.collection("payments").doc("dummy_pay_1"), {
    transactionCode: "TXN-DUMMY-001",
    picnicPlanId: "dummy_plan_1",
    picnicPlanName: "Oakridge Spring Picnic",
    participantId: "dummy_part_1",
    participantName: "Nadia Reed",
    registrationId: "dummy_reg_1",
    amount: 300.0,
    paymentDate: "2026-08-02",
    method: "BANK_TRANSFER",
    reference: "BT-4412",
    description: "Initial partial transfer",
    overpaymentAuthorized: true,
    recordedByUid: ADMIN_DUMMY_UID,
    recordedByUsername: "dummy_organizer",
    voided: false,
    createdAt: t4,
    updatedAt: t4,
  });
  payBatch.update(adminDummyDb.collection("picnic_participants").doc("dummy_reg_1"), {
    amountPaid: 300.0,
    remainingBalance: 0.0,
    paymentStatus: "PAID",
    updatedAt: t4,
  });
  await assertSucceeds(payBatch.commit());

  const t5 = pastDate(7000);
  const settleBatch = adminDummyDb.batch();
  settleBatch.update(adminDummyDb.collection("payments").doc("dummy_pay_1"), {
    amount: 500.0,
    updatedAt: t5,
  });
  settleBatch.update(adminDummyDb.collection("picnic_participants").doc("dummy_reg_1"), {
    amountPaid: 500.0,
    remainingBalance: 0.0,
    paymentStatus: "PAID",
    updatedAt: t5,
  });
  await assertSucceeds(settleBatch.commit());

  await assertSucceeds(
    adminDummyDb.collection("expenses").doc("dummy_exp_1").set({
      title: "Sandwich Catering",
      category: "FOOD_AND_GROCERIES",
      amount: 120.0,
      expenseDate: "2026-08-05",
      paidTo: "Valley Deli",
      description: "Lunch boxes",
      picnicPlanId: "dummy_plan_1",
      picnicPlanName: "Oakridge Spring Picnic",
      addedByUid: ADMIN_DUMMY_UID,
      addedByUsername: "dummy_organizer",
      createdAt: t5,
      updatedAt: t5,
    })
  );
  await assertSucceeds(
    adminDummyDb.collection("expenses").doc("dummy_exp_1").update({
      amount: 135.0,
      updatedAt: pastDate(6500),
    })
  );
  await assertSucceeds(adminDummyDb.collection("expenses").doc("dummy_exp_1").delete());

  // Role isolation check: regular dummy admin cannot update workspace settings or create other admins
  await assertFails(
    adminDummyDb.collection("settings").doc("shared_auth").update({
      workspaceName: "Blocked Rename",
      updatedByUid: ADMIN_DUMMY_UID,
      updatedAt: pastDate(6000),
    })
  );

  // 6. Super Admin deactivates admin.dummy@example.com -> access revoked immediately, then reactivated -> restored cleanly
  const t6 = pastDate(5000);
  const deactBatch = superDummyDb.batch();
  deactBatch.update(superDummyDb.collection("admin_accounts").doc("dummy_organizer"), {
    active: false,
    updatedAt: t6,
  });
  deactBatch.delete(superDummyDb.collection("admins").doc(ADMIN_DUMMY_UID));
  deactBatch.set(superDummyDb.collection("activity_logs").doc("log_dummy_deact"), {
    adminUid: SUPER_DUMMY_UID,
    adminUsername: "super_dummy",
    actionType: "ADMIN_DEACTIVATED",
    entityType: "ADMIN",
    entityId: "dummy_organizer",
    summary: "Deactivated admin dummy_organizer",
    details: "Access paused",
    createdAt: t6,
  });
  await assertSucceeds(deactBatch.commit());

  // Revoked immediately
  await assertFails(adminDummyDb.collection("picnic_plans").get());

  // Reactivate cleanly
  const t7 = pastDate(4000);
  const reactBatch = superDummyDb.batch();
  reactBatch.update(superDummyDb.collection("admin_accounts").doc("dummy_organizer"), {
    active: true,
    updatedAt: t7,
  });
  reactBatch.set(superDummyDb.collection("admins").doc(ADMIN_DUMMY_UID), {
    uid: ADMIN_DUMMY_UID,
    accountKey: "dummy_organizer",
    username: "dummy_organizer",
    displayName: "Dummy Organizer",
    email: "admin.dummy@example.com",
    role: "ADMIN",
    createdAt: t7,
    updatedAt: t7,
  });
  reactBatch.set(superDummyDb.collection("activity_logs").doc("log_dummy_react"), {
    adminUid: SUPER_DUMMY_UID,
    adminUsername: "super_dummy",
    actionType: "ADMIN_ACTIVATED",
    entityType: "ADMIN",
    entityId: "dummy_organizer",
    summary: "Activated admin dummy_organizer",
    details: "Access restored",
    createdAt: t7,
  });
  await assertSucceeds(reactBatch.commit());

  // Restored: dummy admin can list plans and change own password
  await assertSucceeds(adminDummyDb.collection("picnic_plans").get());
  await assertSucceeds(
    adminDummyDb.collection("admin_accounts").doc("dummy_organizer").update({
      passwordHash: "rotatedhash1234567890abcdef123",
      passwordSalt: "rotatedsalt12",
      updatedAt: pastDate(3000),
    })
  );
});

test("Downloaders on other devices submit PENDING requests, wait for Super Admin approval, then add people and payments", async () => {
  const aliceDb = await seedBootstrapSuperAdmin();

  const DOWNLOADER_UID = "downloader_uid_888";
  const downloaderDb = testEnv
    .authenticatedContext(DOWNLOADER_UID, {
      email: "newuser@example.com",
      email_verified: true,
    })
    .firestore();

  // Before approval, downloader cannot read plans or self-activate
  await assertFails(downloaderDb.collection("picnic_plans").get());
  const now = pastDate(4000);
  await assertFails(
    downloaderDb.collection("admin_accounts").doc("bad_instant_active").set({
      accountKey: "bad_instant_active",
      username: "bad_instant_active",
      displayName: "Bypass Attempt",
      email: "newuser@example.com",
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      status: "ACTIVE",
      linkedUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Downloader submits a PENDING access request (active: false, status: 'PENDING')
  await assertSucceeds(
    downloaderDb.collection("admin_accounts").doc("newuser_account").set({
      accountKey: "newuser_account",
      username: "newuser",
      displayName: "New App User",
      phone: "+15550001111",
      email: "newuser@example.com",
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: false,
      status: "PENDING",
      linkedUid: "",
      createdByUsername: "newuser",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Still cannot claim admins/{uid} or read workspace until approved
  await assertFails(
    downloaderDb.collection("admins").doc(DOWNLOADER_UID).set({
      uid: DOWNLOADER_UID,
      accountKey: "newuser_account",
      username: "newuser",
      displayName: "New App User",
      email: "newuser@example.com",
      role: "ADMIN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(downloaderDb.collection("picnic_plans").get());

  // Super Admin approves the pending request
  const approveTs = pastDate(3500);
  await assertSucceeds(
    aliceDb.collection("admin_accounts").doc("newuser_account").update({
      active: true,
      status: "ACTIVE",
      updatedAt: approveTs,
    })
  );

  // Downloader claims their approved account
  const claimTs = pastDate(3200);
  const claimBatch = downloaderDb.batch();
  claimBatch.update(downloaderDb.collection("admin_accounts").doc("newuser_account"), {
    linkedUid: DOWNLOADER_UID,
    updatedAt: claimTs,
  });
  claimBatch.set(downloaderDb.collection("admins").doc(DOWNLOADER_UID), {
    uid: DOWNLOADER_UID,
    accountKey: "newuser_account",
    username: "newuser",
    displayName: "New App User",
    email: "newuser@example.com",
    role: "ADMIN",
    createdAt: claimTs,
    updatedAt: claimTs,
  });
  claimBatch.set(downloaderDb.collection("activity_logs").doc("log_downloader_join"), {
    adminUid: DOWNLOADER_UID,
    adminUsername: "newuser",
    actionType: "ADMIN_REGISTERED",
    entityType: "ADMIN",
    entityId: DOWNLOADER_UID,
    summary: "Approved admin unlocked workspace",
    details: "Claimed approved admin account",
    createdAt: claimTs,
  });
  await assertSucceeds(claimBatch.commit());

  // Now the approved downloader can access workspace features
  await assertSucceeds(downloaderDb.collection("picnic_plans").get());

  // Downloader adds people with CONFIRMED, DENIED, and MAYBE attendance options
  const t2 = pastDate(3000);
  await assertSucceeds(
    downloaderDb.collection("participants").doc("part_confirmed").set({
      fullName: "David Confirm",
      phone: "+15551234567",
      address: "123 Elm St",
      registrationDate: "2026-08-01",
      notes: "Vegetarian",
      archived: false,
      attendanceStatus: "CONFIRMED",
      createdByUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: t2,
      updatedAt: t2,
    })
  );

  await assertSucceeds(
    downloaderDb.collection("participants").doc("part_denied").set({
      fullName: "Emma Deny",
      phone: "+15551234568",
      address: "456 Oak St",
      registrationDate: "2026-08-01",
      notes: "Out of town",
      archived: false,
      attendanceStatus: "DENIED",
      createdByUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: t2,
      updatedAt: t2,
    })
  );

  await assertSucceeds(
    downloaderDb.collection("participants").doc("part_maybe").set({
      fullName: "Frank Maybe",
      phone: "+15551234569",
      address: "789 Pine St",
      registrationDate: "2026-08-01",
      notes: "Depends on weather",
      archived: false,
      attendanceStatus: "MAYBE",
      createdByUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: t2,
      updatedAt: t2,
    })
  );

  // Invalid attendance status fails validation
  await assertFails(
    downloaderDb.collection("participants").doc("part_invalid").set({
      fullName: "Invalid Status",
      phone: "+15551234570",
      address: "100 Bad St",
      registrationDate: "2026-08-01",
      notes: "",
      archived: false,
      attendanceStatus: "UNKNOWN_STATUS",
      createdByUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: t2,
      updatedAt: t2,
    })
  );

  // Downloader can add a plan, register participant, and record payment
  const t3 = pastDate(2000);
  await assertSucceeds(
    downloaderDb.collection("picnic_plans").doc("plan_sunset").set({
      name: "Sunset Lake Picnic",
      destination: "Sunset Lake",
      picnicDate: "2026-08-25",
      startTime: "04:00 PM",
      returnTime: "09:00 PM",
      startingLocation: "Clubhouse",
      transportationDetails: "Carpool",
      estimatedBudget: 400.0,
      perPersonContribution: 40.0,
      foodMenu: "BBQ",
      activities: "Kayaking, bonfire",
      specialInstructions: "Bring swimwear",
      description: "Evening picnic",
      status: "UPCOMING",
      archived: false,
      createdByUid: DOWNLOADER_UID,
      createdByUsername: "newuser",
      createdAt: t3,
      updatedAt: t3,
    })
  );

  await assertSucceeds(
    downloaderDb.collection("picnic_participants").doc("reg_david").set({
      picnicPlanId: "plan_sunset",
      picnicPlanName: "Sunset Lake Picnic",
      participantId: "part_confirmed",
      participantName: "David Confirm",
      registrationDate: "2026-08-02",
      amountPayable: 40.0,
      amountPaid: 40.0,
      remainingBalance: 0.0,
      paymentStatus: "PAID",
      attendanceStatus: "CONFIRMED",
      notes: "All set",
      active: true,
      createdByUid: DOWNLOADER_UID,
      createdAt: t3,
      updatedAt: t3,
    })
  );

  await assertSucceeds(
    downloaderDb.collection("payments").doc("pay_david").set({
      transactionCode: "TXN-DAVID-001",
      picnicPlanId: "plan_sunset",
      picnicPlanName: "Sunset Lake Picnic",
      participantId: "part_confirmed",
      participantName: "David Confirm",
      registrationId: "reg_david",
      amount: 500.0,
      paymentDate: "2026-08-02",
      method: "CASH",
      reference: "Cash on add",
      description: "Initial payment on add",
      overpaymentAuthorized: false,
      recordedByUid: DOWNLOADER_UID,
      recordedByUsername: "newuser",
      voided: false,
      createdAt: t3,
      updatedAt: t3,
    })
  );
});

test("Only Biswo Main Super User can add or remove any user or super user; secondary SUPER_ADMIN is blocked", async () => {
  const BISWO_UID = "biswo_master_uid_001";
  const CO_SUPER_UID = "co_super_uid_002";
  const REGULAR_UID = "regular_user_uid_003";

  const biswoDb = testEnv
    .authenticatedContext(BISWO_UID, {
      email: "biswoprakash337@gmail.com",
      email_verified: true,
    })
    .firestore();

  const coSuperDb = testEnv
    .authenticatedContext(CO_SUPER_UID, {
      email: "cosuper@example.com",
      email_verified: true,
    })
    .firestore();

  const regularDb = testEnv
    .authenticatedContext(REGULAR_UID, {
      email: "downloader1@example.com",
      email_verified: true,
    })
    .firestore();

  // 1. Even if a regular downloader opens the app first, they can only create ADMIN + pending_biswo
  const t0 = pastDate(15000);
  const firstRunBatch = regularDb.batch();
  firstRunBatch.set(regularDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Picnic Planner",
    currencySymbol: "$",
    sharedKeyHash: "hash1234567890123456789012345678",
    sharedKeySalt: "salt12345678",
    superAdminUid: "pending_biswo",
    updatedByUid: REGULAR_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  firstRunBatch.set(regularDb.collection("admin_accounts").doc("downloader1"), {
    accountKey: "downloader1",
    username: "downloader1",
    displayName: "Downloader One",
    email: "downloader1@example.com",
    role: "ADMIN",
    passwordHash: "passhash123456789012345678901234",
    passwordSalt: "psalt12345678",
    active: true,
    linkedUid: REGULAR_UID,
    createdByUsername: "downloader1",
    createdAt: t0,
    updatedAt: t0,
  });
  firstRunBatch.set(regularDb.collection("admins").doc(REGULAR_UID), {
    uid: REGULAR_UID,
    accountKey: "downloader1",
    username: "downloader1",
    displayName: "Downloader One",
    email: "downloader1@example.com",
    role: "ADMIN",
    createdAt: t0,
    updatedAt: t0,
  });
  await assertSucceeds(firstRunBatch.commit());

  // Regular user cannot add or remove other users or claim SUPER_ADMIN
  await assertFails(
    regularDb.collection("admin_accounts").doc("someone_else").set({
      accountKey: "someone_else",
      username: "someone_else",
      displayName: "Someone Else",
      email: "else@example.com",
      role: "ADMIN",
      passwordHash: "passhash123456789012345678901234",
      passwordSalt: "psalt12345678",
      active: true,
      linkedUid: "",
      createdByUsername: "downloader1",
      createdAt: pastDate(12000),
      updatedAt: pastDate(12000),
    })
  );

  // 2. Biswo (biswoprakash337@gmail.com) signs in later and automatically holds Main Super Admin authority
  const t1 = pastDate(10000);
  const biswoBatch = biswoDb.batch();
  biswoBatch.update(biswoDb.collection("settings").doc("shared_auth"), {
    superAdminUid: BISWO_UID,
    updatedByUid: BISWO_UID,
    updatedAt: t1,
  });
  biswoBatch.set(biswoDb.collection("admin_accounts").doc("biswo"), {
    accountKey: "biswo",
    username: "biswo",
    displayName: "Biswo",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    passwordHash: "biswohash12345678901234567890123",
    passwordSalt: "bsalt12345678",
    active: true,
    linkedUid: BISWO_UID,
    createdByUsername: "biswo",
    createdAt: t1,
    updatedAt: t1,
  });
  biswoBatch.set(biswoDb.collection("admins").doc(BISWO_UID), {
    uid: BISWO_UID,
    accountKey: "biswo",
    username: "biswo",
    displayName: "Biswo",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    createdAt: t1,
    updatedAt: t1,
  });
  await assertSucceeds(biswoBatch.commit());

  // 3. Biswo adds a secondary SUPER_ADMIN (cosuper) directly
  const t2 = pastDate(8000);
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("cosuper").set({
      accountKey: "cosuper",
      username: "cosuper",
      displayName: "Co Super",
      email: "cosuper@example.com",
      role: "SUPER_ADMIN",
      passwordHash: "cosuperhash123456789012345678901",
      passwordSalt: "csalt12345678",
      active: true,
      linkedUid: CO_SUPER_UID,
      createdByUsername: "biswo",
      createdAt: t2,
      updatedAt: t2,
    })
  );
  await assertSucceeds(
    biswoDb.collection("admins").doc(CO_SUPER_UID).set({
      uid: CO_SUPER_UID,
      accountKey: "cosuper",
      username: "cosuper",
      displayName: "Co Super",
      email: "cosuper@example.com",
      role: "SUPER_ADMIN",
      createdAt: t2,
      updatedAt: t2,
    })
  );

  // 4. Secondary SUPER_ADMIN CANNOT add or remove any user, nor delete Biswo
  await assertFails(
    coSuperDb.collection("admin_accounts").doc("new_invite").set({
      accountKey: "new_invite",
      username: "new_invite",
      displayName: "Unauthorized Add",
      email: "unauth@example.com",
      role: "ADMIN",
      passwordHash: "passhash123456789012345678901234",
      passwordSalt: "psalt12345678",
      active: true,
      linkedUid: "",
      createdByUsername: "cosuper",
      createdAt: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );
  await assertFails(coSuperDb.collection("admin_accounts").doc("downloader1").delete());
  await assertFails(coSuperDb.collection("admin_accounts").doc("biswo").delete());
  await assertFails(coSuperDb.collection("admins").doc(BISWO_UID).delete());

  // 5. ONLY Biswo can remove any user OR super user (cosuper & downloader1)
  await assertSucceeds(biswoDb.collection("admins").doc(CO_SUPER_UID).delete());
  await assertSucceeds(biswoDb.collection("admin_accounts").doc("cosuper").delete());
  await assertSucceeds(biswoDb.collection("admins").doc(REGULAR_UID).delete());
  await assertSucceeds(biswoDb.collection("admin_accounts").doc("downloader1").delete());
});

test("Admins can only update or delete their own created records; cross-admin tampering is rejected", async () => {
  const aliceDb = await seedBootstrapSuperAdmin();
  const ADMIN_1_UID = "admin_one_uid_111";
  const ADMIN_2_UID = "admin_two_uid_222";

  // Super admin Alice creates two active admin accounts
  const t0 = pastDate(10000);
  for (const [key, uid, name] of [
    ["admin1", ADMIN_1_UID, "Admin One"],
    ["admin2", ADMIN_2_UID, "Admin Two"],
  ]) {
    await aliceDb.collection("admin_accounts").doc(key).set({
      accountKey: key,
      username: key,
      displayName: name,
      email: `${key}@example.com`,
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      linkedUid: uid,
      createdByUsername: "alice",
      createdAt: t0,
      updatedAt: t0,
    });
    await aliceDb.collection("admins").doc(uid).set({
      uid: uid,
      accountKey: key,
      username: key,
      displayName: name,
      email: `${key}@example.com`,
      role: "ADMIN",
      createdAt: t0,
      updatedAt: t0,
    });
  }

  const admin1Db = testEnv
    .authenticatedContext(ADMIN_1_UID, {
      email: "admin1@example.com",
      email_verified: true,
    })
    .firestore();

  const admin2Db = testEnv
    .authenticatedContext(ADMIN_2_UID, {
      email: "admin2@example.com",
      email_verified: true,
    })
    .firestore();

  // Admin 1 creates a picnic plan and an expense
  const t1 = pastDate(8000);
  await assertSucceeds(
    admin1Db.collection("picnic_plans").doc("plan_admin1").set({
      name: "Admin 1 Plan",
      destination: "Highland Park",
      picnicDate: "2026-09-10",
      startTime: "10:00 AM",
      returnTime: "04:00 PM",
      startingLocation: "Main Gate",
      transportationDetails: "Van",
      estimatedBudget: 300.0,
      perPersonContribution: 30.0,
      foodMenu: "Snacks",
      activities: "Games",
      specialInstructions: "None",
      description: "Admin 1 created plan",
      status: "UPCOMING",
      archived: false,
      createdByUid: ADMIN_1_UID,
      createdByUsername: "admin1",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  await assertSucceeds(
    admin1Db.collection("expenses").doc("exp_admin1").set({
      title: "Sound System Rental",
      category: "MISCELLANEOUS",
      amount: 80.0,
      expenseDate: "2026-09-01",
      paidTo: "Audio Shack",
      description: "Speakers",
      picnicPlanId: "plan_admin1",
      picnicPlanName: "Admin 1 Plan",
      addedByUid: ADMIN_1_UID,
      addedByUsername: "admin1",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Admin 2 (different admin) CANNOT update or delete Admin 1's plan or expense
  await assertFails(
    admin2Db.collection("picnic_plans").doc("plan_admin1").update({
      name: "Tampered by Admin 2",
      updatedAt: pastDate(5000),
    })
  );
  await assertFails(admin2Db.collection("picnic_plans").doc("plan_admin1").delete());
  await assertFails(
    admin2Db.collection("expenses").doc("exp_admin1").update({
      amount: 150.0,
      updatedAt: pastDate(5000),
    })
  );
  await assertFails(admin2Db.collection("expenses").doc("exp_admin1").delete());

  // Admin 1 CAN update and delete their own records
  await assertSucceeds(
    admin1Db.collection("expenses").doc("exp_admin1").update({
      amount: 90.0,
      updatedAt: pastDate(4000),
    })
  );
  await assertSucceeds(admin1Db.collection("expenses").doc("exp_admin1").delete());

  // Super Admin Alice CAN manage Admin 1's records
  await assertSucceeds(
    aliceDb.collection("picnic_plans").doc("plan_admin1").update({
      status: "COMPLETED",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(aliceDb.collection("picnic_plans").doc("plan_admin1").delete());
});

test("Kotlin repository query parity & Biswo sole Super Admin purge of legacy AlokKumar", async () => {
  const BISWO_UID = "biswo_uid_sole_999";
  const ALOK_UID = "alok_legacy_uid_000";
  const DUMMY_ADMIN_UID = "dummy_admin_uid_777";

  const biswoDb = testEnv
    .authenticatedContext(BISWO_UID, {
      email: "biswoprakash337@gmail.com",
      email_verified: true,
    })
    .firestore();

  const dummyAdminDb = testEnv
    .authenticatedContext(DUMMY_ADMIN_UID, {
      email: "Admin.Dummy@Example.com",
      email_verified: true,
    })
    .firestore();

  const alokDb = testEnv
    .authenticatedContext(ALOK_UID, {
      email: "alokkumar@example.com",
      email_verified: true,
    })
    .firestore();

  // Seed legacy AlokKumar SUPER_ADMIN and dummy admin with Rules Disabled
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("settings").doc("shared_auth").set({
      workspaceName: "Meadow Picnic Club",
      currencySymbol: "$",
      sharedKeyHash: "hash1234567890123456789012345678",
      sharedKeySalt: "salt12345678",
      superAdminUid: BISWO_UID,
      updatedByUid: BISWO_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admin_accounts").doc("biswo").set({
      accountKey: "biswo",
      username: "biswo.py",
      displayName: "biswo.py",
      email: "biswoprakash337@gmail.com",
      role: "SUPER_ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      linkedUid: BISWO_UID,
      createdByUsername: "biswo.py",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admins").doc(BISWO_UID).set({
      uid: BISWO_UID,
      accountKey: "biswo",
      username: "biswo.py",
      displayName: "biswo.py",
      email: "biswoprakash337@gmail.com",
      role: "SUPER_ADMIN",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admin_accounts").doc("alokkumar").set({
      accountKey: "alokkumar",
      username: "AlokKumar",
      displayName: "AlokKumar",
      email: "alokkumar@example.com",
      role: "SUPER_ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      linkedUid: ALOK_UID,
      createdByUsername: "AlokKumar",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admins").doc(ALOK_UID).set({
      uid: ALOK_UID,
      accountKey: "alokkumar",
      username: "AlokKumar",
      displayName: "AlokKumar",
      email: "alokkumar@example.com",
      role: "SUPER_ADMIN",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admin_accounts").doc("dummy_admin").set({
      accountKey: "dummy_admin",
      username: "dummy_admin",
      displayName: "Dummy Admin",
      email: "admin.dummy@example.com",
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      linkedUid: DUMMY_ADMIN_UID,
      createdByUsername: "biswo.py",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("admins").doc(DUMMY_ADMIN_UID).set({
      uid: DUMMY_ADMIN_UID,
      accountKey: "dummy_admin",
      username: "dummy_admin",
      displayName: "Dummy Admin",
      email: "admin.dummy@example.com",
      role: "ADMIN",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Legacy AlokKumar cannot delete Biswo or manage settings
  await assertFails(alokDb.collection("admin_accounts").doc("biswo").delete());
  await assertFails(
    alokDb.collection("settings").doc("shared_auth").update({
      workspaceName: "Alok Hijack",
      updatedByUid: ALOK_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Biswo deletes legacy AlokKumar cleanly
  await assertSucceeds(biswoDb.collection("admins").doc(ALOK_UID).delete());
  await assertSucceeds(biswoDb.collection("admin_accounts").doc("alokkumar").delete());

  // Kotlin repository query filters succeed for Admin.Dummy@Example.com
  await assertSucceeds(dummyAdminDb.collection("picnic_plans").where("archived", "==", false).get());
  await assertSucceeds(dummyAdminDb.collection("participants").where("archived", "==", false).get());
  await assertSucceeds(dummyAdminDb.collection("picnic_participants").where("active", "==", true).get());
  await assertSucceeds(dummyAdminDb.collection("payments").where("voided", "==", false).limit(100).get());
  await assertSucceeds(dummyAdminDb.collection("expenses").limit(100).get());
  await assertSucceeds(dummyAdminDb.collection("activity_logs").orderBy("createdAt", "desc").limit(100).get());
});

test("New admin added under biswo.py supports scoped sign-in discovery, configuration, and unlock claim", async () => {
  const BISWO_UID = "biswo_uid_config_001";
  const RAHUL_UID = "rahul_uid_config_002";
  const OTHER_UID = "other_device_uid_003";

  const biswoDb = testEnv
    .authenticatedContext(BISWO_UID, {
      email: "biswoprakash337@gmail.com",
      email_verified: true,
    })
    .firestore();

  const rahulDb = testEnv
    .authenticatedContext(RAHUL_UID, {
      email: "Rahul@Example.com",
      email_verified: true,
    })
    .firestore();

  const otherDeviceDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: "other.device@example.com",
      email_verified: true,
    })
    .firestore();

  const t0 = pastDate(12000);
  const bootstrapBatch = biswoDb.batch();
  bootstrapBatch.set(biswoDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Picnic Planner",
    currencySymbol: "$",
    sharedKeyHash: "hash1234567890123456789012345678",
    sharedKeySalt: "salt12345678",
    superAdminUid: BISWO_UID,
    updatedByUid: BISWO_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  bootstrapBatch.set(biswoDb.collection("admin_accounts").doc("biswo"), {
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    passwordHash: "hash1234567890123456789012345678",
    passwordSalt: "salt12345678",
    active: true,
    linkedUid: BISWO_UID,
    createdByUsername: "biswo.py",
    createdAt: t0,
    updatedAt: t0,
  });
  bootstrapBatch.set(biswoDb.collection("admins").doc(BISWO_UID), {
    uid: BISWO_UID,
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    createdAt: t0,
    updatedAt: t0,
  });
  await assertSucceeds(bootstrapBatch.commit());

  // 1. biswo.py adds new admin rahul
  const t1 = pastDate(10000);
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("rahul").set({
      accountKey: "rahul",
      username: "rahul",
      displayName: "Rahul Kumar",
      email: "rahul@example.com",
      role: "ADMIN",
      passwordHash: "rahulhash12345678901234567890123",
      passwordSalt: "rsalt1234567",
      active: true,
      linkedUid: "",
      createdByUsername: "biswo.py",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // biswo.py lists admin_accounts -> sees both biswo and rahul
  const listSnap = await assertSucceeds(biswoDb.collection("admin_accounts").get());
  if (listSnap.size !== 2) {
    throw new Error(`Expected 2 admin_accounts under biswo.py, got ${listSnap.size}`);
  }

  // 2. Unlinked other device & Rahul CANNOT run unscoped list or read someone else's email
  await assertFails(otherDeviceDb.collection("admin_accounts").get());
  await assertFails(rahulDb.collection("admin_accounts").get());
  await assertFails(
    rahulDb.collection("admin_accounts").where("email", "==", "biswoprakash337@gmail.com").get()
  );

  // 3. Rahul CAN run scoped own-email lookup (even with mixed-case auth email)
  const scopedSnap = await assertSucceeds(
    rahulDb.collection("admin_accounts").where("email", "==", "rahul@example.com").limit(5).get()
  );
  if (scopedSnap.size !== 1 || scopedSnap.docs[0].id !== "rahul") {
    throw new Error("Expected scoped email lookup to return rahul invite");
  }

  // 4. Rahul unlocks via credential sign-in gate and claims account
  const t2 = pastDate(8000);
  const unlockBatch = rahulDb.batch();
  unlockBatch.update(rahulDb.collection("admin_accounts").doc("rahul"), {
    linkedUid: RAHUL_UID,
    updatedAt: t2,
  });
  unlockBatch.set(rahulDb.collection("admins").doc(RAHUL_UID), {
    uid: RAHUL_UID,
    accountKey: "rahul",
    username: "rahul",
    displayName: "Rahul Kumar",
    email: "rahul@example.com",
    role: "ADMIN",
    createdAt: t2,
    updatedAt: t2,
  });
  unlockBatch.set(rahulDb.collection("activity_logs").doc("log_rahul_unlock"), {
    adminUid: RAHUL_UID,
    adminUsername: "rahul",
    actionType: "ADMIN_LOGIN",
    entityType: "ADMIN",
    entityId: RAHUL_UID,
    summary: "Admin rahul unlocked workspace",
    details: "Verified username, password, and shared authentication key.",
    createdAt: t2,
  });
  await assertSucceeds(unlockBatch.commit());

  // 5. biswo.py reconfigures Rahul (displayName, email, passwordHash/Salt + linked admins/{uid})
  const t3 = pastDate(6000);
  const configBatch = biswoDb.batch();
  configBatch.update(biswoDb.collection("admin_accounts").doc("rahul"), {
    displayName: "Rahul S.",
    email: "rahul.updated@example.com",
    passwordHash: "newhash123456789012345678901234",
    passwordSalt: "newsalt12345",
    updatedAt: t3,
  });
  configBatch.update(biswoDb.collection("admins").doc(RAHUL_UID), {
    displayName: "Rahul S.",
    email: "rahul.updated@example.com",
    updatedAt: t3,
  });
  configBatch.set(biswoDb.collection("activity_logs").doc("log_rahul_config"), {
    adminUid: BISWO_UID,
    adminUsername: "biswo.py",
    actionType: "ADMIN_CONFIGURED",
    entityType: "ADMIN",
    entityId: "rahul",
    summary: "Updated configuration for admin 'rahul'",
    details: "Display: Rahul S., Email: rahul.updated@example.com, Password reset",
    createdAt: t3,
  });
  await assertSucceeds(configBatch.commit());

  // 6. Rahul cannot tamper with biswo.py
  await assertFails(
    rahulDb.collection("admin_accounts").doc("biswo").update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );
});

test("Server-side governance: normal admin gets 403 on admin_accounts list, permissions enforced, biswo.py protected, soft delete preserves data", async () => {
  const BISWO_UID = "biswo_gov_uid_001";
  const STAFF_UID = "staff_gov_uid_002";

  const biswoDb = testEnv
    .authenticatedContext(BISWO_UID, {
      email: "biswoprakash337@gmail.com",
      email_verified: true,
    })
    .firestore();

  const staffDb = testEnv
    .authenticatedContext(STAFF_UID, {
      email: "staff.gov@example.com",
      email_verified: true,
    })
    .firestore();

  const t0 = pastDate(15000);
  const initBatch = biswoDb.batch();
  initBatch.set(biswoDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Picnic Planner",
    currencySymbol: "$",
    sharedKeyHash: "hash1234567890123456789012345678",
    sharedKeySalt: "salt12345678",
    superAdminUid: BISWO_UID,
    updatedByUid: BISWO_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  initBatch.set(biswoDb.collection("admin_accounts").doc("biswo"), {
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    passwordHash: "hash1234567890123456789012345678",
    passwordSalt: "salt12345678",
    active: true,
    status: "ACTIVE",
    permissions: ["view_plans", "manage_plans", "view_participants", "manage_participants", "view_payments", "manage_payments", "view_expenses", "manage_expenses", "view_reports", "view_activity_logs"],
    sessionVersion: 1,
    linkedUid: BISWO_UID,
    createdByUsername: "biswo.py",
    createdAt: t0,
    updatedAt: t0,
  });
  initBatch.set(biswoDb.collection("admins").doc(BISWO_UID), {
    uid: BISWO_UID,
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    permissions: ["view_plans", "manage_plans", "view_participants", "manage_participants", "view_payments", "manage_payments", "view_expenses", "manage_expenses", "view_reports", "view_activity_logs"],
    sessionVersion: 1,
    createdAt: t0,
    updatedAt: t0,
  });
  await assertSucceeds(initBatch.commit());

  // biswo.py cannot delete, deactivate, suspend, or demote itself
  await assertFails(biswoDb.collection("admin_accounts").doc("biswo").delete());
  await assertFails(biswoDb.collection("admins").doc(BISWO_UID).delete());
  await assertFails(
    biswoDb.collection("admin_accounts").doc("biswo").update({
      active: false,
      status: "INACTIVE",
      updatedAt: pastDate(12000),
    })
  );
  await assertFails(
    biswoDb.collection("admin_accounts").doc("biswo").update({
      role: "ADMIN",
      updatedAt: pastDate(12000),
    })
  );

  // biswo.py creates read-only normal admin
  const readOnlyPerms = ["view_plans", "view_participants", "view_payments", "view_expenses", "view_reports", "view_activity_logs"];
  const t1 = pastDate(10000);
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("staff_ro").set({
      accountKey: "staff_ro",
      username: "staff_ro",
      displayName: "Read Only Staff",
      phone: "555-0101",
      email: "staff.gov@example.com",
      role: "ADMIN",
      passwordHash: "staffhash12345678901234567890123",
      passwordSalt: "ssalt1234567",
      active: true,
      status: "ACTIVE",
      permissions: readOnlyPerms,
      mustChangePassword: true,
      sessionVersion: 1,
      linkedUid: STAFF_UID,
      createdByUsername: "biswo.py",
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    biswoDb.collection("admins").doc(STAFF_UID).set({
      uid: STAFF_UID,
      accountKey: "staff_ro",
      username: "staff_ro",
      displayName: "Read Only Staff",
      email: "staff.gov@example.com",
      role: "ADMIN",
      permissions: readOnlyPerms,
      sessionVersion: 1,
      mustChangePassword: true,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Normal admin gets 403 (PERMISSION_DENIED) trying to list admin_accounts or create another admin
  await assertFails(staffDb.collection("admin_accounts").get());
  await assertFails(
    staffDb.collection("admin_accounts").doc("rogue").set({
      accountKey: "rogue",
      username: "rogue",
      displayName: "Rogue",
      email: "rogue@example.com",
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: false,
      status: "PENDING",
      linkedUid: "",
      createdByUsername: "staff_ro",
      createdAt: pastDate(9000),
      updatedAt: pastDate(9000),
    })
  );

  // Read-only admin CAN read picnic_plans, CANNOT create/modify picnic_plans
  await assertSucceeds(staffDb.collection("picnic_plans").get());
  await assertFails(
    staffDb.collection("picnic_plans").doc("blocked_plan").set({
      name: "Blocked Plan",
      destination: "Lake",
      picnicDate: "2026-10-01",
      startTime: "09:00 AM",
      returnTime: "05:00 PM",
      startingLocation: "Gate",
      transportationDetails: "Bus",
      estimatedBudget: 100.0,
      perPersonContribution: 10.0,
      foodMenu: "Food",
      activities: "Walk",
      specialInstructions: "None",
      description: "Should fail without manage_plans",
      status: "DRAFT",
      archived: false,
      createdByUid: STAFF_UID,
      createdByUsername: "staff_ro",
      createdAt: pastDate(8000),
      updatedAt: pastDate(8000),
    })
  );

  // biswo.py grants manage_plans -> plan creation succeeds immediately
  const t2 = pastDate(7000);
  const fullPerms = [...readOnlyPerms, "manage_plans"];
  const permBatch = biswoDb.batch();
  permBatch.update(biswoDb.collection("admin_accounts").doc("staff_ro"), {
    permissions: fullPerms,
    updatedAt: t2,
  });
  permBatch.update(biswoDb.collection("admins").doc(STAFF_UID), {
    permissions: fullPerms,
    updatedAt: t2,
  });
  await assertSucceeds(permBatch.commit());

  await assertSucceeds(
    staffDb.collection("picnic_plans").doc("allowed_plan").set({
      name: "Allowed Plan",
      destination: "Lake",
      picnicDate: "2026-10-01",
      startTime: "09:00 AM",
      returnTime: "05:00 PM",
      startingLocation: "Gate",
      transportationDetails: "Bus",
      estimatedBudget: 100.0,
      perPersonContribution: 10.0,
      foodMenu: "Food",
      activities: "Walk",
      specialInstructions: "None",
      description: "Allowed with manage_plans",
      status: "DRAFT",
      archived: false,
      createdByUid: STAFF_UID,
      createdByUsername: "staff_ro",
      createdAt: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );

  // Soft delete revokes admins/{uid} & sets deletedAt while preserving allowed_plan & audit logs
  const t3 = pastDate(4000);
  const delBatch = biswoDb.batch();
  delBatch.update(biswoDb.collection("admin_accounts").doc("staff_ro"), {
    active: false,
    status: "INACTIVE",
    deletedAt: t3,
    deletedBy: "biswo.py",
    sessionVersion: 2,
    updatedAt: t3,
  });
  delBatch.delete(biswoDb.collection("admins").doc(STAFF_UID));
  delBatch.set(biswoDb.collection("activity_logs").doc("log_soft_del"), {
    adminUid: BISWO_UID,
    adminUsername: "biswo.py",
    actorUsername: "biswo.py",
    targetAccountKey: "staff_ro",
    actionType: "ADMIN_SOFT_DELETED",
    entityType: "ADMIN",
    entityId: "staff_ro",
    summary: "Soft-deleted admin staff_ro",
    details: "Audit logs and plan records retained.",
    oldValues: "status=ACTIVE",
    newValues: "status=INACTIVE,deletedAt=set",
    clientInfo: "Test Device",
    result: "SUCCESS",
    createdAt: t3,
  });
  await assertSucceeds(delBatch.commit());

  // Revoked staff loses all access, yet allowed_plan remains intact for biswo.py
  await assertFails(staffDb.collection("picnic_plans").get());
  const preservedSnap = await assertSucceeds(biswoDb.collection("picnic_plans").doc("allowed_plan").get());
  if (!preservedSnap.exists) {
    throw new Error("Expected plan created by soft-deleted admin to remain intact.");
  }
});

test("Legacy biswo_py protection, self-request email lookup, and repeat admin login sync work while blocking escalation", async () => {
  const BISWO_UID = "biswo_legacy_uid";
  const STAFF_UID = "staff_repeat_uid";
  const biswoDb = testEnv.authenticatedContext(BISWO_UID, { email: "biswoprakash337@gmail.com", email_verified: true }).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID, { email: "Repeat.Admin@Example.com", email_verified: true }).firestore();
  const t0 = pastDate(20000);

  // Seed legacy biswo_py doc and legacy standard admin doc
  await assertSucceeds(
    biswoDb.collection("settings").doc("shared_auth").set({
      workspaceName: "Tara Tareni picnic",
      currencySymbol: "$",
      sharedKeyHash: "abcdef1234567890abcdef1234567890",
      sharedKeySalt: "salt12345678",
      superAdminUid: BISWO_UID,
      updatedByUid: BISWO_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("biswo_py").set({
      accountKey: "biswo_py",
      username: "biswo.py",
      displayName: "biswo.py",
      email: "biswoprakash337@gmail.com",
      role: "SUPER_ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      linkedUid: BISWO_UID,
      createdByUsername: "biswo.py",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // biswo_py cannot be deleted or deactivated even under legacy biswo_py doc key
  await assertFails(biswoDb.collection("admin_accounts").doc("biswo_py").delete());
  await assertFails(biswoDb.collection("admin_accounts").doc("biswo_py").update({ active: false, updatedAt: pastDate(1000) }));

  // biswo.py CAN update lastLoginAt cleanly
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("biswo_py").update({
      lastLoginAt: pastDate(500),
      lastLoginClient: "Pixel 9 (Android 15)",
      updatedAt: pastDate(500),
    })
  );

  // Create normal admin bound to lowercase email and a legacy admins/{uid} without permissions/sessionVersion
  const t1 = pastDate(10000);
  await assertSucceeds(
    biswoDb.collection("admin_accounts").doc("repeat_admin").set({
      accountKey: "repeat_admin",
      username: "repeat_admin",
      displayName: "Repeat Admin",
      email: "repeat.admin@example.com",
      role: "ADMIN",
      passwordHash: "hash1234567890123456789012345678",
      passwordSalt: "salt12345678",
      active: true,
      status: "ACTIVE",
      permissions: ["view_plans", "manage_plans"],
      sessionVersion: 2,
      linkedUid: STAFF_UID,
      createdByUsername: "biswo.py",
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    biswoDb.collection("admins").doc(STAFF_UID).set({
      uid: STAFF_UID,
      accountKey: "repeat_admin",
      username: "repeat_admin",
      displayName: "Repeat Admin",
      email: "Repeat.Admin@Example.com",
      role: "ADMIN",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Self-lookup by lowercase email query succeeds; querying all or another email fails
  await assertSucceeds(
    staffDb.collection("admin_accounts").where("email", "==", "repeat.admin@example.com").limit(1).get()
  );
  await assertFails(
    staffDb.collection("admin_accounts").where("email", "==", "biswoprakash337@gmail.com").limit(1).get()
  );

  // Repeat login syncing permissions & sessionVersion from admin_accounts + lowercase email succeeds
  await assertSucceeds(
    staffDb.collection("admins").doc(STAFF_UID).update({
      displayName: "Repeat Admin",
      email: "repeat.admin@example.com",
      permissions: ["view_plans", "manage_plans"],
      sessionVersion: 2,
      mustChangePassword: false,
      updatedAt: pastDate(500),
    })
  );

  // Escalating permissions beyond admin_accounts or forging role still fails
  await assertFails(
    staffDb.collection("admins").doc(STAFF_UID).update({
      permissions: ["view_plans", "manage_plans", "manage_payments"],
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    staffDb.collection("admins").doc(STAFF_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: pastDate(200),
    })
  );
});

test("Superuser biswo.py can rename non-Biswo admin username and sync admins session while blocking regular admin escalation", async () => {
  const BISWO_UID = "biswo_rename_uid";
  const TARGET_UID = "target_rename_uid";
  const biswoDb = testEnv.authenticatedContext(BISWO_UID, { email: "biswoprakash337@gmail.com", email_verified: true }).firestore();
  const targetDb = testEnv.authenticatedContext(TARGET_UID, { email: "rename.target@example.com", email_verified: true }).firestore();
  const t0 = pastDate(20000);

  const setupBatch = biswoDb.batch();
  setupBatch.set(biswoDb.collection("settings").doc("shared_auth"), {
    workspaceName: "Picnic Workspace",
    currencySymbol: "$",
    sharedKeyHash: "abcdef1234567890abcdef1234567890",
    sharedKeySalt: "salt12345678",
    superAdminUid: BISWO_UID,
    updatedByUid: BISWO_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  setupBatch.set(biswoDb.collection("admin_accounts").doc("biswo"), {
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    passwordHash: "hash1234567890123456789012345678",
    passwordSalt: "salt12345678",
    active: true,
    status: "ACTIVE",
    linkedUid: BISWO_UID,
    createdByUsername: "biswo.py",
    createdAt: t0,
    updatedAt: t0,
  });
  setupBatch.set(biswoDb.collection("admins").doc(BISWO_UID), {
    uid: BISWO_UID,
    accountKey: "biswo",
    username: "biswo.py",
    displayName: "biswo.py",
    email: "biswoprakash337@gmail.com",
    role: "SUPER_ADMIN",
    sessionVersion: 1,
    createdAt: t0,
    updatedAt: t0,
  });
  setupBatch.set(biswoDb.collection("admin_accounts").doc("old_ops"), {
    accountKey: "old_ops",
    username: "old_ops",
    displayName: "Old Ops",
    phone: "9876543210",
    email: "rename.target@example.com",
    role: "ADMIN",
    passwordHash: "hash1234567890123456789012345678",
    passwordSalt: "salt12345678",
    active: true,
    status: "ACTIVE",
    permissions: ["view_plans", "manage_plans"],
    sessionVersion: 1,
    linkedUid: TARGET_UID,
    createdByUsername: "biswo.py",
    createdAt: t0,
    updatedAt: t0,
  });
  setupBatch.set(biswoDb.collection("admins").doc(TARGET_UID), {
    uid: TARGET_UID,
    accountKey: "old_ops",
    username: "old_ops",
    displayName: "Old Ops",
    email: "rename.target@example.com",
    role: "ADMIN",
    permissions: ["view_plans", "manage_plans"],
    sessionVersion: 1,
    createdAt: t0,
    updatedAt: t0,
  });
  await assertSucceeds(setupBatch.commit());

  // Regular admin cannot change their own username or accountKey
  await assertFails(
    targetDb.collection("admin_accounts").doc("old_ops").update({
      username: "hijacked_name",
      displayName: "Hijacked",
      updatedAt: pastDate(10000),
    })
  );
  await assertFails(
    targetDb.collection("admins").doc(TARGET_UID).update({
      username: "hijacked_name",
      accountKey: "hijacked_name",
      updatedAt: pastDate(10000),
    })
  );

  // biswo.py cannot rename its own Biswo username
  await assertFails(
    biswoDb.collection("admin_accounts").doc("biswo").update({
      username: "other_super",
      updatedAt: pastDate(9000),
    })
  );

  // biswo.py CAN rename in-place (casing) and migrate doc key old_ops -> lead_ops atomically + sync admins/{uid}
  const t1 = pastDate(8000);
  const renameBatch = biswoDb.batch();
  renameBatch.set(biswoDb.collection("admin_accounts").doc("lead_ops"), {
    accountKey: "lead_ops",
    username: "lead.ops",
    displayName: "Lead Operations",
    phone: "9998887776",
    email: "lead.ops@example.com",
    role: "ADMIN",
    passwordHash: "hash1234567890123456789012345678",
    passwordSalt: "salt12345678",
    active: true,
    status: "ACTIVE",
    permissions: ["view_plans", "manage_plans"],
    sessionVersion: 1,
    linkedUid: TARGET_UID,
    createdByUsername: "biswo.py",
    createdAt: t0,
    updatedAt: t1,
  });
  renameBatch.delete(biswoDb.collection("admin_accounts").doc("old_ops"));
  renameBatch.update(biswoDb.collection("admins").doc(TARGET_UID), {
    accountKey: "lead_ops",
    username: "lead.ops",
    displayName: "Lead Operations",
    email: "lead.ops@example.com",
    updatedAt: t1,
  });
  await assertSucceeds(renameBatch.commit());

  const newSnap = await assertSucceeds(biswoDb.collection("admin_accounts").doc("lead_ops").get());
  const oldSnap = await assertSucceeds(biswoDb.collection("admin_accounts").doc("old_ops").get());
  if (!newSnap.exists || oldSnap.exists || newSnap.data().username !== "lead.ops") {
    throw new Error("Expected admin_accounts rename migration to lead_ops to persist cleanly.");
  }
});


