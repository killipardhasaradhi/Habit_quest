const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const ADMIN_UID = "admin_uid_9";
const ADMIN_EMAIL = "pardhasaradhikilli273@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 1000) {
  return new Date(Date.now() - msOffset);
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
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("challenges").where("visibility", "==", "PUBLIC").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set({
      userId: ALICE_UID,
      title: "Hack",
      category: "Study",
      priority: "HIGH",
      dueDateMillis: Date.now(),
      completed: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Engine 1: Profile creation enforces STUDENT role & zero XP; blocks self-escalation & ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const now = pastDate(2000);

  // Valid profile create (mirrors Kotlin UserProfile map without @DocumentId id)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      username: "alice_cse",
      bio: "B.Tech CSE Year 1",
      collegeName: "NIT Trichy",
      department: "CSE",
      hostel: "Opal",
      academicYear: "1st Year",
      goals: ["Study", "Fitness"],
      profileVisibility: "PUBLIC",
      leaderboardOptIn: true,
      xp: 0,
      level: 1,
      coins: 0,
      unlockedItems: [],
      role: "STUDENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject role self-escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ORGANISER",
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject self-creating a profile with ADMIN role
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob_hack",
      profileVisibility: "PUBLIC",
      leaderboardOptIn: true,
      xp: 9999,
      level: 50,
      coins: 9999,
      role: "ADMIN",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("PII Isolation: Private account settings cannot be read by another user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@uni.edu",
      aiRecommendationsEnabled: true,
      aiShareHabits: true,
      aiShareStats: true,
      habitRemindersEnabled: true,
      taskRemindersEnabled: true,
      socialNotificationsEnabled: true,
      quietHoursStart: 23,
      quietHoursEnd: 7,
      deactivated: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
});

test("Engine 2: Tasks, Habits, Routines, Check-ins enforce owner isolation & editCount increment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  // Task create & partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "Submit Math Assignment",
      notes: "Chapter 4 exercises",
      category: "Study",
      priority: "HIGH",
      dueDateMillis: Date.now() + 86400000,
      completed: false,
      subtasks: ["Q1-Q5", "Q6-Q10"],
      completedSubtasks: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      completed: true,
      completedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Habit create with explicit unit & minCompletionValue
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_1").set({
      userId: ALICE_UID,
      title: "Solve DSA Problems",
      description: "Daily coding practice",
      category: "Study",
      scheduleType: "DAILY",
      scheduledDays: [1, 2, 3, 4, 5, 6, 7],
      weeklyTargetCount: 7,
      targetValue: 20,
      minCompletionValue: 5,
      unit: "questions",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "HIGH",
      visibility: "FRIENDS",
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-12",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Idempotent Check-in create & editCount increment
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_1_2026-12-12").set({
      userId: ALICE_UID,
      habitId: "hab_1",
      dateKey: "2026-12-12",
      loggedValue: 12,
      targetValue: 20,
      status: "PARTIAL",
      editCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_1_2026-12-12").update({
      loggedValue: 20,
      status: "COMPLETED",
      editCount: 1,
      lastEditNote: "Finished remaining 8 questions",
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot list or read Alice's tasks or checkins
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_1_2026-12-12").get());
});

test("Engine 3 & Rule 5: Student cannot create officialCollege=true challenge or self-approve organiser request", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const now = pastDate(2000);

  // Student-created public challenge succeeds
  await assertSucceeds(
    aliceDb.collection("challenges").doc("chl_student_1").set({
      creatorId: ALICE_UID,
      creatorName: "Alice Sharma",
      creatorRole: "STUDENT",
      title: "7-Day Reading Sprint",
      description: "Read 20 pages daily for 7 days",
      category: "Reading",
      targetValue: 140,
      unit: "pages",
      durationDays: 7,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "Self-check daily reading progress",
      inviteCode: "READ7",
      participantLimit: 50,
      participantCount: 1,
      xpReward: 150,
      coinReward: 30,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Student trying to create official college challenge fails
  await assertFails(
    aliceDb.collection("challenges").doc("chl_fake_official").set({
      creatorId: ALICE_UID,
      creatorName: "Alice Sharma",
      creatorRole: "STUDENT",
      title: "Fake Official",
      description: "Attempted official challenge",
      category: "Fitness",
      targetValue: 30,
      unit: "minutes",
      durationDays: 7,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "Rules",
      inviteCode: "FAKE1",
      participantLimit: 100,
      participantCount: 1,
      xpReward: 200,
      coinReward: 40,
      officialCollege: true,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Aligned public query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("challenges").where("visibility", "==", "PUBLIC").get());
  await assertFails(aliceDb.collection("challenges").get());

  // Organiser request: student can submit PENDING, cannot self-approve, unverified email spoof fails, verified admin succeeds
  await assertSucceeds(
    aliceDb.collection("organiser_requests").doc("req_1").set({
      userId: ALICE_UID,
      userName: "Alice Sharma",
      collegeId: "nit_trichy",
      collegeName: "NIT Trichy",
      roleReason: "Hostel coding club coordinator",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("organiser_requests").doc("req_1").update({
      status: "APPROVED",
      reviewedBy: ALICE_UID,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    spoofAdminDb.collection("organiser_requests").doc("req_1").update({
      status: "APPROVED",
      reviewedBy: "spoof_uid",
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    adminDb.collection("organiser_requests").doc("req_1").update({
      status: "APPROVED",
      reviewedBy: ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );
});

test("Engine 4: XP Ledger is append-only and rejects modification or deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_hab_1_2026-12-12").set({
      userId: ALICE_UID,
      sourceType: "CHECKIN",
      sourceId: "hab_1_2026-12-12",
      description: "Completed Solve DSA Problems",
      xpDelta: 25,
      coinDelta: 5,
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_hab_1_2026-12-12").update({
      xpDelta: 500,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_hab_1_2026-12-12").delete()
  );
});
