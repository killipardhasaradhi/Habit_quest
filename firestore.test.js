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
const CHARLIE_UID = "charlie_uid_3";
const ADMIN_UID = "admin_uid_9";
const LEGACY_ADMIN_EMAIL = "pardhasaradhikilli273@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 1000) {
  return new Date(Date.now() - msOffset);
}

function pairId(a, b) {
  return a < b ? `${a}_${b}` : `${b}_${a}`;
}

function adminContext() {
  return testEnv
    .authenticatedContext(ADMIN_UID, { admin: true, email_verified: true })
    .firestore();
}

async function seedDoc(path, data) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(path).set(data);
  });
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
  await assertFails(unauthDb.collection("leaderboards").doc(ALICE_UID).get());
});

test("Engine 1: Profile creation enforces STUDENT role & zero balances; blocks XP/coin/role/college self-modification", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@uni.edu", email_verified: true }).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      username: "alice_cse",
      bio: "B.Tech CSE Year 1",
      profileVisibility: "PRIVATE",
      leaderboardOptIn: false,
      xp: 0,
      level: 1,
      coins: 0,
      unlockedItems: [],
      role: "STUDENT",
      verifiedCollegeId: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject direct XP, level, coins, unlockedItems, role, and verifiedCollegeId tampering
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ xp: 500, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ level: 10, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ coins: 999, updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ unlockedItems: ["badge_gold"], updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "ORGANISER", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ role: "ADMIN", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ verifiedCollegeId: "mit_fake", updatedAt: pastDate(500) }));

  // Reject ghost field
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isVerified: true, updatedAt: pastDate(500) }));

  // Reject creating profile with pre-loaded XP/coins/ADMIN role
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

  // Allowed profile fields still succeed (displayName, visibility, avatarPhotoBase64 bounded)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice S.",
      avatarPhotoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarPhotoBase64: "A".repeat(145000),
      updatedAt: pastDate(200),
    })
  );
});

test("Hardcoded admin email WITHOUT admin claim or admins/{uid} doc is DENIED admin privileges", async () => {
  const emailOnlyDb = testEnv
    .authenticatedContext("legacy_email_uid", { email: LEGACY_ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("organiser_requests").doc("req_email_check").set({
      userId: ALICE_UID,
      userName: "Alice",
      collegeId: "nit_trichy",
      collegeName: "NIT Trichy",
      roleReason: "Coding club coordinator",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Even with verified legacy email, missing admin claim / admins/{uid} must FAIL
  await assertFails(emailOnlyDb.collection("users").get());
  await assertFails(emailOnlyDb.collection("reports").get());
  await assertFails(
    emailOnlyDb.collection("organiser_requests").doc("req_email_check").update({
      status: "APPROVED",
      reviewedBy: "legacy_email_uid",
      updatedAt: pastDate(500),
    })
  );

  // Trusted admins/{uid} document grants admin access
  await seedDoc(`admins/legacy_email_uid`, { role: "ADMIN", grantedAt: now });
  await assertSucceeds(
    emailOnlyDb.collection("organiser_requests").doc("req_email_check").update({
      status: "APPROVED",
      reviewedBy: "legacy_email_uid",
      updatedAt: pastDate(400),
    })
  );

  // Non-admins cannot read/write admins collection
  await assertFails(aliceDb.collection("admins").doc("alice_uid_1").set({ role: "ADMIN" }));
  await assertFails(aliceDb.collection("admins").doc("legacy_email_uid").get());
});

test("Privacy: 5-tier visibility (PRIVATE, FRIENDS, GROUPS, COLLEGE, PUBLIC), private/academic isolation, and public leaderboards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(3000);

  await seedDoc(`users/${ALICE_UID}`, {
    userId: ALICE_UID,
    displayName: "Alice",
    username: "alice_priv",
    profileVisibility: "PRIVATE",
    leaderboardOptIn: false,
    xp: 100,
    level: 2,
    coins: 20,
    role: "STUDENT",
    verifiedCollegeId: "college_a",
    createdAt: now,
    updatedAt: now,
  });
  await seedDoc(`users/${BOB_UID}`, {
    userId: BOB_UID,
    displayName: "Bob",
    username: "bob_student",
    profileVisibility: "PRIVATE",
    leaderboardOptIn: false,
    xp: 50,
    level: 1,
    coins: 10,
    role: "STUDENT",
    verifiedCollegeId: "college_a",
    createdAt: now,
    updatedAt: now,
  });
  await seedDoc(`users/${CHARLIE_UID}`, {
    userId: CHARLIE_UID,
    displayName: "Charlie",
    username: "charlie_other",
    profileVisibility: "PRIVATE",
    leaderboardOptIn: false,
    xp: 50,
    level: 1,
    coins: 10,
    role: "STUDENT",
    verifiedCollegeId: "college_b",
    createdAt: now,
    updatedAt: now,
  });

  // private/account and private/academic strictly owner-only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@uni.edu",
      aiRecommendationsEnabled: false,
      aiShareHabits: false,
      aiShareStats: false,
      aiConsentAccepted: false,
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
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("academic").set({
      userId: ALICE_UID,
      collegeName: "NIT Trichy",
      department: "CSE",
      hostel: "Opal",
      academicYear: "2nd Year",
      goals: ["Crack internships"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("academic").get());

  // PRIVATE profile blocks strangers
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // FRIENDS visibility: PENDING fails, ACCEPTED succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileVisibility: "FRIENDS",
      updatedAt: pastDate(2000),
    })
  );
  await seedDoc(`friendships/${pairId(ALICE_UID, BOB_UID)}`, {
    userIds: [ALICE_UID, BOB_UID].sort(),
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    requesterName: "Alice",
    recipientName: "Bob",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await seedDoc(`friendships/${pairId(ALICE_UID, BOB_UID)}`, {
    userIds: [ALICE_UID, BOB_UID].sort(),
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    requesterName: "Alice",
    recipientName: "Bob",
    status: "ACCEPTED",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).get());

  // COLLEGE visibility: same verifiedCollegeId succeeds, other college fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileVisibility: "COLLEGE",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).get());

  // GROUPS visibility: relies on server-managed group_links/{pair} (clients cannot read/write it)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileVisibility: "GROUPS",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).get());
  await assertFails(charlieDb.collection("group_links").doc(pairId(ALICE_UID, CHARLIE_UID)).set({ active: true }));
  await seedDoc(`group_links/${pairId(ALICE_UID, CHARLIE_UID)}`, { count: 1 });
  await assertSucceeds(charlieDb.collection("users").doc(ALICE_UID).get());

  // Check-ins remain owner-only even when profile is PUBLIC
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profileVisibility: "PUBLIC",
      leaderboardOptIn: true,
      updatedAt: pastDate(500),
    })
  );
  await seedDoc(`users/${ALICE_UID}/checkins/hab1_2026-12-12`, {
    userId: ALICE_UID,
    habitId: "hab1",
    dateKey: "2026-12-12",
    loggedValue: 1,
    targetValue: 1,
    status: "COMPLETED",
    editCount: 0,
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab1_2026-12-12").get());

  // Leaderboards are server-write-only & expose only opted-in PUBLIC entries
  await seedDoc(`leaderboards/${ALICE_UID}`, {
    userId: ALICE_UID,
    displayName: "Alice",
    username: "alice_priv",
    avatarColorHex: "#10B981",
    xp: 100,
    level: 2,
    profileVisibility: "PUBLIC",
    leaderboardOptIn: true,
  });
  await seedDoc(`leaderboards/${CHARLIE_UID}`, {
    userId: CHARLIE_UID,
    displayName: "Charlie",
    username: "charlie_other",
    avatarColorHex: "#3B82F6",
    xp: 50,
    level: 1,
    profileVisibility: "PRIVATE",
    leaderboardOptIn: false,
  });
  await assertSucceeds(
    bobDb
      .collection("leaderboards")
      .where("profileVisibility", "==", "PUBLIC")
      .where("leaderboardOptIn", "==", true)
      .get()
  );
  await assertFails(bobDb.collection("leaderboards").doc(CHARLIE_UID).get());
  await assertFails(
    aliceDb.collection("leaderboards").doc(ALICE_UID).set({ xp: 99999, profileVisibility: "PUBLIC", leaderboardOptIn: true })
  );
});

test("Engine 4: xp_ledger and redemptions reject ALL client creation/tampering (server-only)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  // Client cannot mint XP or coin ledger entries
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_fake").set({
      userId: ALICE_UID,
      sourceType: "CHECKIN",
      sourceId: "fake",
      description: "Forged XP",
      xpDelta: 500,
      coinDelta: 200,
      createdAt: now,
    })
  );

  // Client cannot forge zero-cost redemptions
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("redemptions").doc("theme_obsidian").set({
      userId: ALICE_UID,
      rewardId: "theme_obsidian",
      rewardTitle: "Obsidian Theme",
      coinCost: 0,
      fulfilmentStatus: "UNLOCKED",
      virtualOnly: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed server-written ledger entry -> active user cannot update or delete
  await seedDoc(`users/${ALICE_UID}/xp_ledger/CHECKIN_h1_2026-12-12`, {
    userId: ALICE_UID,
    sourceType: "CHECKIN",
    sourceId: "h1_2026-12-12",
    description: "Completed habit",
    xpDelta: 20,
    coinDelta: 5,
    createdAt: now,
  });
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_h1_2026-12-12").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_h1_2026-12-12").update({ xpDelta: 500 }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_h1_2026-12-12").delete());

  // After account deactivation, owner can erase ledger entry for account deletion
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      aiRecommendationsEnabled: false,
      aiShareHabits: false,
      aiShareStats: false,
      aiConsentAccepted: false,
      habitRemindersEnabled: true,
      taskRemindersEnabled: true,
      socialNotificationsEnabled: true,
      quietHoursStart: 23,
      quietHoursEnd: 7,
      deactivated: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("xp_ledger").doc("CHECKIN_h1_2026-12-12").delete());
});

test("Engine 3: Challenge progress forgery, reward inflation, invite hijacking, and participantCount manipulation are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  // Student challenge cannot exceed XP/coin caps or spoof officialCollege
  await assertFails(
    aliceDb.collection("challenges").doc("chl_over_xp").set({
      creatorId: ALICE_UID,
      creatorName: "Alice",
      creatorRole: "STUDENT",
      title: "Inflated Reward Sprint",
      description: "Attempted huge XP reward",
      category: "Study",
      targetValue: 7,
      unit: "sessions",
      durationDays: 7,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "Daily check-in",
      inviteCode: "OVERXP",
      participantLimit: 50,
      participantCount: 1,
      xpReward: 900,
      coinReward: 50,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid challenge creation
  await assertSucceeds(
    aliceDb.collection("challenges").doc("chl_valid").set({
      creatorId: ALICE_UID,
      creatorName: "Alice",
      creatorRole: "STUDENT",
      title: "7-Day Reading Sprint",
      description: "Read 20 pages daily",
      category: "Reading",
      targetValue: 140,
      unit: "pages",
      durationDays: 7,
      visibility: "PUBLIC",
      verificationMode: "SELF",
      rulesSummary: "Honest daily reading",
      inviteCode: "READ07",
      participantLimit: 50,
      participantCount: 1,
      xpReward: 120,
      coinReward: 25,
      officialCollege: false,
      moderationStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invite index: Bob cannot hijack Alice's invite code
  await assertSucceeds(
    aliceDb.collection("challenge_invites").doc("READ07").set({
      challengeId: "chl_valid",
      creatorId: ALICE_UID,
      title: "7-Day Reading Sprint",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("challenge_invites").doc("READ07").update({
      title: "Hijacked Title",
    })
  );

  // Creator cannot mutate xpReward/targetValue/verificationMode after creation
  await assertFails(
    aliceDb.collection("challenges").doc("chl_valid").update({ xpReward: 400, updatedAt: pastDate(500) })
  );

  // Non-creator participantCount delta must be strictly ±1
  await assertFails(
    bobDb.collection("challenges").doc("chl_valid").update({ participantCount: 40, updatedAt: pastDate(500) })
  );
  await assertSucceeds(
    bobDb.collection("challenges").doc("chl_valid").update({ participantCount: 2, updatedAt: pastDate(500) })
  );

  // Challenge membership: cannot join with forged progress or status COMPLETED
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_valid").set({
      userId: BOB_UID,
      challengeId: "chl_valid",
      challengeTitle: "7-Day Reading Sprint",
      targetValue: 140,
      unit: "pages",
      currentProgress: 140,
      status: "COMPLETED",
      xpReward: 120,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid join at progress=0, ACTIVE
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_valid").set({
      userId: BOB_UID,
      challengeId: "chl_valid",
      challengeTitle: "7-Day Reading Sprint",
      targetValue: 140,
      unit: "pages",
      currentProgress: 0,
      status: "ACTIVE",
      xpReward: 120,
      lastContributedDateKey: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot directly forge progress or COMPLETED status from client
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_valid").update({
      currentProgress: 140,
      status: "COMPLETED",
      updatedAt: pastDate(300),
    })
  );

  // Leave -> Rejoin (reset to 0) still works
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_valid").update({
      status: "LEFT",
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("challenge_memberships").doc("chl_valid").update({
      status: "ACTIVE",
      currentProgress: 0,
      lastContributedDateKey: "",
      updatedAt: pastDate(100),
    })
  );
});

test("Group challenges isolate per-member progress keys; competitions restrict non-organiser edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").set({
      name: "Finals Squad",
      description: "Daily study challenges",
      leaderId: ALICE_UID,
      memberIds: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      moderatorIds: [ALICE_UID],
      privacy: "PRIVATE",
      inviteCode: "FINAL1",
      sharedGoalTitle: "",
      sharedGoalTarget: 10,
      sharedGoalProgress: 0,
      sharedGoalUnit: "sessions",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").set({
      groupId: "grp_1",
      groupLeaderId: ALICE_UID,
      creatorId: BOB_UID,
      creatorName: "Bob",
      title: "Solve 15 Numericals",
      description: "Physics Ch. 3",
      targetValue: 15,
      unit: "problems",
      memberIds: [ALICE_UID, BOB_UID],
      progressByUser: { [ALICE_UID]: 2, [BOB_UID]: 0 },
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can update ONLY his own progress within 0..targetValue
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").update({
      [`progressByUser.${BOB_UID}`]: 10,
      [`memberNames.${BOB_UID}`]: "Bob",
      updatedAt: pastDate(500),
    })
  );
  // Bob CANNOT overwrite Alice's progress or exceed targetValue
  await assertFails(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").update({
      [`progressByUser.${ALICE_UID}`]: 15,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").update({
      [`progressByUser.${BOB_UID}`]: 99,
      updatedAt: pastDate(300),
    })
  );
  // Bob cannot decrease his own progress either
  await assertFails(
    bobDb.collection("groups").doc("grp_1").collection("challenges").doc("gchl_1").update({
      [`progressByUser.${BOB_UID}`]: 1,
      updatedAt: pastDate(200),
    })
  );

  // Competitions: non-organiser can only add/remove themselves
  await assertSucceeds(
    aliceDb.collection("competitions").doc("comp_1").set({
      title: "Campus Sprint",
      description: "7-day coding sprint",
      scope: "INDIVIDUAL",
      visibility: "PUBLIC",
      organiserId: ALICE_UID,
      participantUids: [ALICE_UID],
      rulesSummary: "Daily commits",
      targetUnit: "sessions",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("competitions").doc("comp_1").update({
      participantUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    bobDb.collection("competitions").doc("comp_1").update({
      participantUids: [BOB_UID, CHARLIE_UID],
      updatedAt: pastDate(200),
    })
  );
});

test("College admin permissions are strictly scoped to their authorised college", async () => {
  const collegeAdminDb = testEnv
    .authenticatedContext("cadmin_1", { collegeAdminId: "college_a", organiser: true, email_verified: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  await seedDoc("colleges/college_a", {
    name: "College A",
    city: "City A",
    verified: true,
    memberCount: 10,
    departments: ["CSE"],
    hostels: ["North"],
    organiserUids: ["cadmin_1"],
    createdAt: now,
    updatedAt: now,
  });
  await seedDoc("colleges/college_b", {
    name: "College B",
    city: "City B",
    verified: true,
    memberCount: 20,
    departments: ["ECE"],
    hostels: ["South"],
    organiserUids: [],
    createdAt: now,
    updatedAt: now,
  });

  // College admin can update departments/hostels of their OWN college
  await assertSucceeds(
    collegeAdminDb.collection("colleges").doc("college_a").update({
      departments: ["CSE", "AI"],
      hostels: ["North", "East"],
      updatedAt: pastDate(500),
    })
  );

  // College admin CANNOT edit verified, memberCount, or another college
  await assertFails(
    collegeAdminDb.collection("colleges").doc("college_a").update({
      memberCount: 999,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    collegeAdminDb.collection("colleges").doc("college_b").update({
      departments: ["Hacked"],
      updatedAt: pastDate(400),
    })
  );

  // Ordinary student cannot mutate memberCount directly (must use setCollegeMembership callable)
  await assertFails(
    aliceDb.collection("colleges").doc("college_a").update({
      memberCount: 11,
      updatedAt: pastDate(300),
    })
  );

  // Trusted global admin can manage verified colleges
  await assertSucceeds(adminContext().collection("colleges").doc("college_b").delete());
});
