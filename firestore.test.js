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

test("Engine 2: Tasks, Habits, Check-ins enforce owner isolation, time windows, MISSED status & editCount increment", async () => {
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

  // Habit create with explicit unit, minCompletionValue, and scheduled time window (9:00 AM - 10:00 AM)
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
      startMinuteOfDay: 540,
      endMinuteOfDay: 600,
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-12",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject out-of-range endMinuteOfDay (> 1440)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_bad_window").set({
      userId: ALICE_UID,
      title: "Invalid Window",
      category: "Study",
      scheduleType: "DAILY",
      weeklyTargetCount: 7,
      targetValue: 1,
      minCompletionValue: 1,
      unit: "sessions",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "HIGH",
      visibility: "PRIVATE",
      startMinuteOfDay: 540,
      endMinuteOfDay: 1500,
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-12",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Flexible Loop-style Yes/No Anytime habit & Measurable habit
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_anytime").set({
      userId: ALICE_UID,
      title: "Revise DSA",
      description: "",
      category: "Coding",
      scheduleType: "FLEX_WEEKLY",
      scheduledDays: [1, 2, 3, 4, 5, 6, 7],
      weeklyTargetCount: 4,
      targetValue: 1,
      minCompletionValue: 1,
      unit: "check-in",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "MEDIUM",
      visibility: "PRIVATE",
      startMinuteOfDay: -1,
      endMinuteOfDay: -1,
      habitType: "YES_NO",
      anytimeToday: true,
      colorHex: "#3B82F6",
      promptQuestion: "Did you revise DSA today?",
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-12",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_bad_type").set({
      userId: ALICE_UID,
      title: "Bad Type",
      category: "Study",
      scheduleType: "DAILY",
      weeklyTargetCount: 7,
      targetValue: 5,
      minCompletionValue: 5,
      unit: "pages",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "MEDIUM",
      visibility: "PRIVATE",
      habitType: "UNKNOWN_TYPE",
      anytimeToday: true,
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

  // Mark habit MISSED via Wrong (X) button
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_1_2026-12-11").set({
      userId: ALICE_UID,
      habitId: "hab_1",
      dateKey: "2026-12-11",
      loggedValue: 0,
      targetValue: 20,
      status: "MISSED",
      editCount: 0,
      lastEditNote: "Marked not completed",
      createdAt: now,
      updatedAt: now,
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

test("Admin pardhukilli273@gmail.com can promote challenges to PLATFORM and resolve user issue reports; user avatarPhotoBase64 bounded", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const primaryAdminEmail = "pardhukilli273@gmail.com";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: primaryAdminEmail, email_verified: true }).firestore();
  const now = pastDate(2000);

  // Alice creates profile + uploads bounded avatarPhotoBase64
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_photo",
      profileVisibility: "PUBLIC",
      leaderboardOptIn: true,
      xp: 0,
      level: 1,
      coins: 0,
      role: "STUDENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarPhotoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: pastDate(500),
    })
  );

  // Oversized avatarPhotoBase64 (>140000 chars) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarPhotoBase64: "A".repeat(145000),
      updatedAt: pastDate(200),
    })
  );

  // Alice submits an app BUG / ISSUE report from Settings
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_issue_1").set({
      reporterId: ALICE_UID,
      targetType: "ISSUE",
      targetId: "app_settings",
      reason: "Reminder timing delay",
      details: "Evening reminder fired 5 minutes late on Android 15.",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin pardhukilli273@gmail.com can list and resolve the issue report
  await assertSucceeds(adminDb.collection("reports").get());
  await assertSucceeds(
    adminDb.collection("reports").doc("rep_issue_1").update({
      status: "RESOLVED",
      adminNote: "Fixed alarm scheduling window in next build.",
      updatedAt: pastDate(400),
    })
  );

  // Student creates community challenge; admin pardhukilli273@gmail.com promotes it to PLATFORM challenge
  await assertSucceeds(
    aliceDb.collection("challenges").doc("chl_comm_1").set({
      creatorId: ALICE_UID,
      creatorName: "Alice",
      creatorRole: "STUDENT",
      title: "Morning Hydration",
      description: "Drink 2L water daily",
      category: "Health",
      targetValue: 7,
      unit: "sessions",
      durationDays: 7,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "Track daily water intake honestly",
      inviteCode: "WATER7",
      participantLimit: 100,
      participantCount: 1,
      xpReward: 120,
      coinReward: 25,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("challenges").doc("chl_comm_1").update({
      creatorRole: "PLATFORM",
      creatorName: "HabitQuest Official",
      moderationStatus: "APPROVED",
      updatedAt: pastDate(300),
    })
  );

  // Admin can directly create a PLATFORM challenge and view all challenges unfiltered
  await assertSucceeds(
    adminDb.collection("challenges").doc("chl_plat_1").set({
      creatorId: ADMIN_UID,
      creatorName: "HabitQuest Official",
      creatorRole: "PLATFORM",
      title: "30-Day Deep Focus",
      description: "Complete 45 minutes of distraction-free study daily",
      category: "Study",
      targetValue: 30,
      unit: "sessions",
      durationDays: 30,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "One verified focus block per day",
      inviteCode: "FOCUS30",
      participantLimit: 5000,
      participantCount: 1,
      xpReward: 300,
      coinReward: 80,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(adminDb.collection("challenges").get());
  await assertSucceeds(adminDb.collection("users").get());
});

test("Tasks support scheduled time windows and missed flag", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_win_1").set({
      userId: ALICE_UID,
      title: "Evening Problem Set",
      notes: "Finish 5 calculus proofs",
      category: "Study",
      priority: "HIGH",
      dueDateMillis: Date.now(),
      startMinuteOfDay: 1080,
      endMinuteOfDay: 1140,
      completed: false,
      missed: false,
      subtasks: [],
      completedSubtasks: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_win_1").update({
      completed: false,
      missed: true,
      updatedAt: pastDate(500),
    })
  );
});

test("WhatsApp-style Challenge Groups: any member can create & log progress, only group creator can delete challenges", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_uid_3").firestore();
  const now = pastDate(3000);

  // Alice creates a challenge group containing Alice and Bob
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").set({
      name: "Finals Grind Squad",
      description: "Daily study challenges only",
      leaderId: ALICE_UID,
      memberIds: [ALICE_UID, BOB_UID],
      memberNames: {
        [ALICE_UID]: "Alice",
        [BOB_UID]: "Bob",
      },
      moderatorIds: [ALICE_UID],
      privacy: "PRIVATE",
      inviteCode: "FINALS",
      sharedGoalTitle: "",
      sharedGoalTarget: 10,
      sharedGoalProgress: 0,
      sharedGoalUnit: "sessions",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Any member (Bob) can create a challenge in the group
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").set({
      groupId: "grp_1",
      groupLeaderId: ALICE_UID,
      creatorId: BOB_UID,
      creatorName: "Bob",
      title: "Solve 15 Physics Numericals",
      description: "Mechanics chapter 3",
      targetValue: 15,
      unit: "problems",
      memberIds: [ALICE_UID, BOB_UID],
      progressByUser: {
        [BOB_UID]: 0,
      },
      memberNames: {
        [ALICE_UID]: "Alice",
        [BOB_UID]: "Bob",
      },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Both Alice and Bob can list group challenges and update progress
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").collection("challenges").where("memberIds", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").update({
      progressByUser: {
        [BOB_UID]: 15,
      },
      memberNames: {
        [ALICE_UID]: "Alice",
        [BOB_UID]: "Bob",
      },
      updatedAt: pastDate(500),
    })
  );

  // Non-member Charlie cannot read or create group challenges
  await assertFails(
    charlieDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").get()
  );
  await assertFails(
    charlieDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_hack").set({
      groupId: "grp_1",
      groupLeaderId: ALICE_UID,
      creatorId: "charlie_uid_3",
      creatorName: "Charlie",
      title: "Intrude",
      targetValue: 5,
      unit: "sessions",
      memberIds: ["charlie_uid_3"],
      progressByUser: { charlie_uid_3: 0 },
      memberNames: { charlie_uid_3: "Charlie" },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob (even though he created gchl_1) CANNOT delete any challenge because Alice is the group creator
  await assertFails(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").delete()
  );

  // Group creator Alice CAN delete any challenge in the group
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").delete()
  );
});

test("Campus Verification: empty until admin verifies campus requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "pardhukilli273@gmail.com", email_verified: true }).firestore();
  const now = pastDate(2000);

  // Alice submits campus verification request
  await assertSucceeds(
    aliceDb.collection("campus_requests").doc("creq_1").set({
      requesterId: ALICE_UID,
      requesterName: "Alice",
      collegeName: "Andhra University",
      city: "Visakhapatnam",
      departments: ["CSE", "ECE"],
      hostels: ["North Block"],
      reason: "Official student council verification request.",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot self-approve or directly create a verified college
  await assertFails(
    aliceDb.collection("campus_requests").doc("creq_1").update({
      status: "APPROVED",
      reviewedBy: ALICE_UID,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("colleges").doc("au_vizag").set({
      name: "Andhra University",
      city: "Visakhapatnam",
      verified: true,
      memberCount: 0,
      departments: ["CSE"],
      hostels: ["North Block"],
      organiserUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin verifies request & publishes college
  await assertSucceeds(
    adminDb.collection("campus_requests").doc("creq_1").update({
      status: "APPROVED",
      reviewedBy: ADMIN_UID,
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    adminDb.collection("colleges").doc("au_vizag").set({
      name: "Andhra University",
      city: "Visakhapatnam",
      verified: true,
      memberCount: 0,
      departments: ["CSE", "ECE"],
      hostels: ["North Block"],
      organiserUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Signed-in user can query verified colleges and increment memberCount on join
  await assertSucceeds(
    aliceDb.collection("colleges").where("verified", "==", true).get()
  );
  await assertSucceeds(
    aliceDb.collection("colleges").doc("au_vizag").update({
      memberCount: 1,
      updatedAt: pastDate(200),
    })
  );

  // Admin can delete a verified college
  await assertSucceeds(
    adminDb.collection("colleges").doc("au_vizag").delete()
  );
});

test("Invite-code join for Study Groups and Private Challenges, plus re-joining LEFT challenge", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  // Alice creates a private challenge + invite index
  await assertSucceeds(
    aliceDb.collection("challenges").doc("chl_priv_1").set({
      creatorId: ALICE_UID,
      creatorName: "Alice",
      creatorRole: "STUDENT",
      title: "Private Cohort Sprint",
      description: "Focused 7-day group sprint",
      category: "Study",
      targetValue: 7,
      unit: "sessions",
      durationDays: 7,
      visibility: "PRIVATE",
      verificationMode: "SELF",
      rulesSummary: "One session per day",
      inviteCode: "COHORT7",
      participantLimit: 25,
      participantCount: 1,
      xpReward: 150,
      coinReward: 30,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("challenge_invites").doc("COHORT7").set({
      challengeId: "chl_priv_1",
      creatorId: ALICE_UID,
      title: "Private Cohort Sprint",
      createdAt: now,
    })
  );

  // Invite list is blocked, exact lookup succeeds
  await assertFails(bobDb.collection("challenge_invites").get());
  await assertSucceeds(bobDb.collection("challenge_invites").doc("COHORT7").get());

  // Bob joins, leaves, and re-joins the private challenge via update
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_priv_1").set({
      userId: BOB_UID,
      challengeId: "chl_priv_1",
      challengeTitle: "Private Cohort Sprint",
      targetValue: 7,
      unit: "sessions",
      currentProgress: 0,
      status: "ACTIVE",
      xpReward: 150,
      lastContributedDateKey: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_priv_1").update({
      status: "LEFT",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_priv_1").update({
      status: "ACTIVE",
      currentProgress: 0,
      lastContributedDateKey: "",
      updatedAt: pastDate(200),
    })
  );

  // Alice creates a study group + group_invites index; Bob self-joins via invite code
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_inv_1").set({
      name: "DSA Study Pod",
      description: "Daily problem solving",
      leaderId: ALICE_UID,
      memberIds: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice" },
      moderatorIds: [ALICE_UID],
      privacy: "INVITE_ONLY",
      inviteCode: "DSAPOD",
      sharedGoalTitle: "Daily DSA",
      sharedGoalTarget: 10,
      sharedGoalProgress: 0,
      sharedGoalUnit: "problems",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("group_invites").doc("DSAPOD").set({
      groupId: "grp_inv_1",
      groupName: "DSA Study Pod",
      leaderId: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("group_invites").get());
  await assertSucceeds(bobDb.collection("group_invites").doc("DSAPOD").get());
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_inv_1").update({
      memberIds: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: pastDate(100),
    })
  );
});

test("Account deletion: owner can erase profile, private settings, xp_ledger, redemptions, and requests after deactivation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_del",
      profileVisibility: "PUBLIC",
      leaderboardOptIn: true,
      xp: 0,
      level: 1,
      coins: 0,
      role: "STUDENT",
      createdAt: now,
      updatedAt: now,
    })
  );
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
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("TASK_t1").set({
      userId: ALICE_UID,
      sourceType: "TASK",
      sourceId: "t1",
      description: "Done",
      xpDelta: 15,
      coinDelta: 5,
      createdAt: now,
    })
  );

  // Active user cannot delete XP ledger entry
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("TASK_t1").delete()
  );

  // Bob cannot delete Alice's account
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Mark deactivated prior to purge -> owner can delete xp_ledger, private/account, and users/{uid}
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
      deactivated: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("TASK_t1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).delete()
  );
});



