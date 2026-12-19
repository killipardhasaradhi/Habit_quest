const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const { createRequire } = require("node:module");
const fs = require("node:fs");
const migrationHelpers = require("./functions/scripts/migrate-private-profiles.js");

const rutRequire = createRequire(require.resolve("@firebase/rules-unit-testing"));
const firebaseCompat = rutRequire("firebase/compat/app");
rutRequire("firebase/compat/firestore");
const serverTimestamp = () => firebaseCompat.firestore.FieldValue.serverTimestamp();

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
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Even with verified legacy email, missing admin claim / admins/{uid} must FAIL
  await assertFails(emailOnlyDb.collection("users").get());
  await assertFails(emailOnlyDb.collection("reports").get());
  await assertFails(
    emailOnlyDb.collection("organiser_requests").doc("req_email_check").update({
      status: "APPROVED",
      reviewedBy: "legacy_email_uid",
      updatedAt: serverTimestamp(),
    })
  );

  // Trusted admins/{uid} document grants admin read access, while organiser_requests updates remain strictly server-only
  await seedDoc(`admins/legacy_email_uid`, { role: "ADMIN", grantedAt: now });
  await assertSucceeds(emailOnlyDb.collection("users").get());
  await assertSucceeds(emailOnlyDb.collection("reports").get());
  await assertSucceeds(emailOnlyDb.collection("organiser_requests").doc("req_email_check").get());
  await assertFails(
    emailOnlyDb.collection("organiser_requests").doc("req_email_check").update({
      status: "APPROVED",
      reviewedBy: "legacy_email_uid",
      updatedAt: serverTimestamp(),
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

  // Direct client deletion of colleges is blocked even for global admin (must use deleteVerifiedCollege callable)
  await assertFails(adminContext().collection("colleges").doc("college_b").delete());
});

// --- PHASE 1.1 SECURITY CORRECTION TESTS ---

test("Phase 1.1 (1): Cannot create pre-completed task to farm XP; normal create->complete flow succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  // Blocked: creating a task already marked completed: true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_forged").set({
      userId: ALICE_UID,
      title: "Fake Completed Task",
      category: "Study",
      priority: "HIGH",
      dueDateMillis: Date.now(),
      completed: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Legitimate flow: create with serverTimestamp() & completed: false, then mark completed: true
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_legit").set({
      userId: ALICE_UID,
      title: "Read Chapter 4",
      category: "Study",
      priority: "MEDIUM",
      dueDateMillis: Date.now(),
      completed: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_legit").update({
      completed: true,
      completedAtMillis: Date.now(),
      updatedAt: serverTimestamp(),
    })
  );
});

test("Phase 1.1 (2): Cannot create habit with forged streak, malformed dateKey check-in, or forge activity_events", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  // Blocked: creating habit with pre-loaded streak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_forged").set({
      userId: ALICE_UID,
      title: "Forged Streak Habit",
      category: "Study",
      scheduleType: "DAILY",
      weeklyTargetCount: 7,
      targetValue: 1,
      minCompletionValue: 1,
      unit: "sessions",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "MEDIUM",
      visibility: "PRIVATE",
      paused: false,
      archived: false,
      currentStreak: 30,
      bestStreak: 30,
      startDateKey: "2026-12-01",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Legitimate habit creation starts at streak 0 with serverTimestamp()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_ok").set({
      userId: ALICE_UID,
      title: "Daily Study",
      category: "Study",
      scheduleType: "DAILY",
      weeklyTargetCount: 7,
      targetValue: 1,
      minCompletionValue: 1,
      unit: "sessions",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "MEDIUM",
      visibility: "PRIVATE",
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-01",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: malformed check-in dateKey
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_ok_bad").set({
      userId: ALICE_UID,
      habitId: "hab_ok",
      dateKey: "2026/12/19",
      loggedValue: 1,
      targetValue: 1,
      status: "COMPLETED",
      editCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Legitimate YYYY-MM-DD check-in succeeds with serverTimestamp()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_ok_2026-12-19").set({
      userId: ALICE_UID,
      habitId: "hab_ok",
      dateKey: "2026-12-19",
      loggedValue: 1,
      targetValue: 1,
      status: "COMPLETED",
      editCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: client cannot forge or alter server-only activity_events
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_events").doc("CHECKIN_hab_ok_2026-12-19").set({
      userId: ALICE_UID,
      sourceType: "CHECKIN",
      sourceId: "hab_ok_2026-12-19",
      habitId: "hab_ok",
      dateKey: "2026-12-19",
      verifiedAt: now,
    })
  );
  await seedDoc(`users/${ALICE_UID}/activity_events/CHECKIN_hab_ok_2026-12-19`, {
    userId: ALICE_UID,
    sourceType: "CHECKIN",
    sourceId: "hab_ok_2026-12-19",
    habitId: "hab_ok",
    dateKey: "2026-12-19",
    verifiedAt: now,
  });
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_events").doc("CHECKIN_hab_ok_2026-12-19").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_events").doc("CHECKIN_hab_ok_2026-12-19").delete()
  );
});

test("Phase 1.1 (3 & 4): Evidence submissions stay server-controlled; self-approval & unauthorized reads blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(2000);

  // Seed challenge membership in PENDING_REVIEW (server-only transition)
  await seedDoc(`users/${ALICE_UID}/challenge_memberships/chl_ev`, {
    userId: ALICE_UID,
    challengeId: "chl_ev",
    challengeTitle: "Lab Report Sprint",
    targetValue: 5,
    unit: "reports",
    currentProgress: 0,
    status: "ACTIVE",
    xpReward: 120,
    completionVerified: false,
    createdAt: now,
    updatedAt: now,
  });

  // Blocked: client cannot self-transition to PENDING_REVIEW, COMPLETED, or completionVerified: true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("challenge_memberships").doc("chl_ev").update({
      status: "PENDING_REVIEW",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("challenge_memberships").doc("chl_ev").update({
      status: "COMPLETED",
      completionVerified: true,
      currentProgress: 5,
      updatedAt: pastDate(500),
    })
  );

  // Blocked: client cannot create or approve /evidence_submissions
  await assertFails(
    aliceDb.collection("evidence_submissions").doc("sub_forged").set({
      submissionId: "sub_forged",
      challengeId: "chl_ev",
      creatorId: BOB_UID,
      submitterId: ALICE_UID,
      verificationMode: "EVIDENCE",
      status: "APPROVED",
      evidenceNote: "I promise I did it!",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed server-written EVIDENCE submission (Alice submitter, Bob accepted friend, Charlie stranger)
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
  await seedDoc("evidence_submissions/sub_ev_1", {
    submissionId: "sub_ev_1",
    challengeId: "chl_ev",
    creatorId: "org_uid_1",
    collegeId: "",
    submitterId: ALICE_UID,
    verificationMode: "EVIDENCE",
    requestedDelta: 1,
    dateKey: "2026-12-19",
    evidenceNote: "Completed lab report draft #1 with citations.",
    status: "PENDING_REVIEW",
    createdAt: now,
    updatedAt: now,
  });
  await seedDoc("evidence_submissions/sub_org_1", {
    submissionId: "sub_org_1",
    challengeId: "chl_org",
    creatorId: "org_uid_1",
    collegeId: "college_a",
    submitterId: ALICE_UID,
    verificationMode: "ORGANISER",
    requestedDelta: 1,
    dateKey: "2026-12-19",
    evidenceNote: "Attended official college seminar.",
    status: "PENDING_REVIEW",
    createdAt: now,
    updatedAt: now,
  });

  // Submitter and accepted friend can READ EVIDENCE submission; stranger cannot
  await assertSucceeds(aliceDb.collection("evidence_submissions").doc("sub_ev_1").get());
  await assertSucceeds(bobDb.collection("evidence_submissions").doc("sub_ev_1").get());
  await assertFails(charlieDb.collection("evidence_submissions").doc("sub_ev_1").get());

  // Accepted friend CANNOT read ORGANISER-only submission
  await assertFails(bobDb.collection("evidence_submissions").doc("sub_org_1").get());

  // Submitter CANNOT self-approve via Firestore write
  await assertFails(
    aliceDb.collection("evidence_submissions").doc("sub_ev_1").update({
      status: "APPROVED",
      reviewerId: ALICE_UID,
      updatedAt: pastDate(200),
    })
  );

  // Legitimate: user can still leave a PENDING_REVIEW challenge
  await seedDoc(`users/${ALICE_UID}/challenge_memberships/chl_pending_leave`, {
    userId: ALICE_UID,
    challengeId: "chl_pending_leave",
    challengeTitle: "Pending Challenge",
    targetValue: 5,
    unit: "sessions",
    currentProgress: 0,
    status: "PENDING_REVIEW",
    pendingSubmissionId: "sub_ev_1",
    xpReward: 100,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("challenge_memberships").doc("chl_pending_leave").update({
      status: "LEFT",
      updatedAt: pastDate(200),
    })
  );
});

test("Phase 1.1 (5): Cannot self-assign verifiedCollegeId/selectedCollegeId or forge college membership requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const collegeAdminDb = testEnv
    .authenticatedContext("cadmin_1", { collegeAdminId: "college_a", organiser: true, email_verified: true })
    .firestore();
  const now = pastDate(2000);

  await seedDoc("colleges/college_a", {
    name: "College A",
    city: "City A",
    verified: true,
    memberCount: 5,
    departments: ["CSE"],
    hostels: ["North"],
    organiserUids: ["cadmin_1"],
    createdAt: now,
    updatedAt: now,
  });

  // Blocked: creating profile with pre-populated selectedCollegeId or verifiedCollegeId
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_col",
      profileVisibility: "PRIVATE",
      leaderboardOptIn: false,
      xp: 0,
      level: 1,
      coins: 0,
      role: "STUDENT",
      selectedCollegeId: "college_a",
      createdAt: now,
      updatedAt: now,
    })
  );

  await seedDoc(`users/${ALICE_UID}`, {
    userId: ALICE_UID,
    displayName: "Alice",
    username: "alice_col",
    profileVisibility: "PRIVATE",
    leaderboardOptIn: false,
    xp: 0,
    level: 1,
    coins: 0,
    role: "STUDENT",
    verifiedCollegeId: "",
    selectedCollegeId: "",
    createdAt: now,
    updatedAt: now,
  });

  // Blocked: updating selectedCollegeId or verifiedCollegeId directly
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ selectedCollegeId: "college_a", updatedAt: pastDate(400) }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ verifiedCollegeId: "college_a", updatedAt: pastDate(400) }));

  // Blocked: client creating or approving college_membership_requests
  await assertFails(
    aliceDb.collection("college_membership_requests").doc("college_a_alice_uid_1").set({
      userId: ALICE_UID,
      collegeId: "college_a",
      status: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  await seedDoc(`college_membership_requests/college_a_${ALICE_UID}`, {
    requestId: `college_a_${ALICE_UID}`,
    userId: ALICE_UID,
    userName: "Alice",
    collegeId: "college_a",
    collegeName: "College A",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  });

  // Owner, college admin of college_a, and global admin can read; Bob cannot
  await assertSucceeds(aliceDb.collection("college_membership_requests").doc(`college_a_${ALICE_UID}`).get());
  await assertSucceeds(collegeAdminDb.collection("college_membership_requests").doc(`college_a_${ALICE_UID}`).get());
  await assertSucceeds(adminContext().collection("college_membership_requests").doc(`college_a_${ALICE_UID}`).get());
  await assertFails(bobDb.collection("college_membership_requests").doc(`college_a_${ALICE_UID}`).get());

  // Even college admin cannot mutate request directly from client (must use callable)
  await assertFails(
    collegeAdminDb.collection("college_membership_requests").doc(`college_a_${ALICE_UID}`).update({
      status: "APPROVED",
      updatedAt: pastDate(200),
    })
  );
});

test("Phase 1.1 (6): Root /users/{uid} rejects academic/personal fields on create & update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(2000);

  for (const [field, value] of [
    ["collegeName", "NIT Trichy"],
    ["department", "CSE"],
    ["hostel", "Opal"],
    ["academicYear", "2nd Year"],
    ["goals", ["Internships"]],
  ]) {
    await assertFails(
      aliceDb.collection("users").doc(ALICE_UID).set({
        userId: ALICE_UID,
        displayName: "Alice",
        username: "alice_priv2",
        profileVisibility: "PUBLIC",
        leaderboardOptIn: true,
        xp: 0,
        level: 1,
        coins: 0,
        role: "STUDENT",
        [field]: value,
        createdAt: now,
        updatedAt: now,
      })
    );
  }

  // Create clean public profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_priv2",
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

  // Blocked: trying to write academic fields onto root doc via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      department: "CSE",
      hostel: "Opal",
      updatedAt: pastDate(500),
    })
  );

  // Public reader reads root doc without academic fields; private/academic remains blocked
  await seedDoc(`users/${ALICE_UID}/private/academic`, {
    userId: ALICE_UID,
    collegeName: "NIT Trichy",
    department: "CSE",
    hostel: "Opal",
    academicYear: "2nd Year",
    goals: ["Study daily"],
    createdAt: now,
    updatedAt: now,
  });
  const pubSnap = await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  const pubData = pubSnap.data();
  for (const field of ["collegeName", "department", "hostel", "academicYear", "goals"]) {
    if (field in pubData) {
      throw new Error(`Private field ${field} leaked in public profile doc!`);
    }
  }
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("academic").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("academic").get());
});

// --- PHASE 1.2 FINAL SECURITY & DEPLOYMENT PREPARATION TESTS ---

test("Phase 1.2 (1): Backdated createdAt is rejected on tasks, habits, checkins, and campus_requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const backdated = pastDate(3600 * 1000);

  // Blocked: backdated task createdAt (attempts to bypass 15-second minimum task age)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_backdated").set({
      userId: ALICE_UID,
      title: "Backdated Task",
      category: "Study",
      priority: "HIGH",
      dueDateMillis: Date.now(),
      completed: false,
      createdAt: backdated,
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: backdated habit createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("hab_backdated").set({
      userId: ALICE_UID,
      title: "Backdated Habit",
      category: "Study",
      scheduleType: "DAILY",
      weeklyTargetCount: 7,
      targetValue: 1,
      minCompletionValue: 1,
      unit: "sessions",
      reduceGoal: false,
      difficulty: "MEDIUM",
      priority: "MEDIUM",
      visibility: "PRIVATE",
      paused: false,
      archived: false,
      currentStreak: 0,
      bestStreak: 0,
      startDateKey: "2026-12-01",
      createdAt: backdated,
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: backdated check-in createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("checkins").doc("hab_1_2026-12-19").set({
      userId: ALICE_UID,
      habitId: "hab_1",
      dateKey: "2026-12-19",
      loggedValue: 1,
      targetValue: 1,
      status: "COMPLETED",
      editCount: 0,
      createdAt: backdated,
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: backdated campus verification request
  await assertFails(
    aliceDb.collection("campus_requests").doc("creq_back").set({
      requesterId: ALICE_UID,
      requesterName: "Alice",
      collegeName: "Backdated College",
      city: "Pune",
      departments: ["CSE"],
      hostels: ["A"],
      reason: "Testing backdate rejection",
      status: "PENDING",
      createdAt: backdated,
      updatedAt: serverTimestamp(),
    })
  );
});

test("Phase 1.2 (2): Direct client college creation/deletion and campus/organiser request updates are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminContext();

  // Legitimate student campus request creation succeeds with serverTimestamp()
  await assertSucceeds(
    aliceDb.collection("campus_requests").doc("creq_1").set({
      requesterId: ALICE_UID,
      requesterName: "Alice",
      collegeName: "Legit Campus",
      city: "Bengaluru",
      departments: ["CSE"],
      hostels: ["North"],
      reason: "Please verify our engineering campus",
      status: "PENDING",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Blocked: even global admin cannot directly mutate colleges or approve campus_requests from client
  await assertFails(
    admDb.collection("colleges").doc("col_direct").set({
      name: "Unauthorized Direct College",
      city: "Delhi",
      verified: true,
      memberCount: 1,
      departments: ["CSE"],
      hostels: ["H1"],
      organiserUids: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    admDb.collection("campus_requests").doc("creq_1").update({
      status: "APPROVED",
      reviewedBy: ADMIN_UID,
      updatedAt: serverTimestamp(),
    })
  );
  // Blocked: student cannot create college directly or approve their own request
  await assertFails(
    aliceDb.collection("campus_requests").doc("creq_1").update({
      status: "APPROVED",
      reviewedBy: ALICE_UID,
      updatedAt: serverTimestamp(),
    })
  );

  // Seed already-approved campus request: student cannot delete processed audit record
  await seedDoc("campus_requests/creq_approved", {
    requesterId: ALICE_UID,
    requesterName: "Alice",
    collegeName: "Done Campus",
    city: "Bengaluru",
    departments: ["CSE"],
    hostels: ["North"],
    reason: "Completed request",
    status: "APPROVED",
    reviewedBy: ADMIN_UID,
    createdAt: pastDate(5000),
    updatedAt: pastDate(2000),
  });
  await assertFails(aliceDb.collection("campus_requests").doc("creq_approved").delete());

  // Blocked: organiser_requests update is strictly server-only (even admin client cannot bypass callable)
  await seedDoc("organiser_requests/oreq_1", {
    userId: ALICE_UID,
    userName: "Alice",
    collegeId: "col_1",
    collegeName: "Done Campus",
    roleReason: "Lead club organiser",
    status: "PENDING",
    createdAt: pastDate(5000),
    updatedAt: pastDate(2000),
  });
  await assertFails(
    admDb.collection("organiser_requests").doc("oreq_1").update({
      status: "APPROVED",
      reviewedBy: ADMIN_UID,
      updatedAt: serverTimestamp(),
    })
  );
});

test("Phase 1.2 (3): Profile migration helper preserves newer private values and detects mismatches before delete", () => {
  const rootData = {
    collegeName: "Old College",
    department: "ECE",
    hostel: "Old Hostel",
    academicYear: "1st Year",
    goals: ["Old Goal"],
  };
  const existingAcademic = {
    collegeName: "Newer Verified College",
    department: "",
    hostel: "Newer Hostel",
    goals: ["Current Goal A", "Current Goal B"],
  };

  const plan = migrationHelpers.computeMigrationPlan("u1", rootData, existingAcademic);
  assert.deepEqual(plan.preservedNewer.sort(), ["collegeName", "goals", "hostel"]);
  assert.deepEqual(plan.toWrite, {
    department: "ECE",
    academicYear: "1st Year",
  });
  assert.deepEqual(plan.expectedAfter, {
    collegeName: "Newer Verified College",
    department: "ECE",
    hostel: "Newer Hostel",
    academicYear: "1st Year",
    goals: ["Current Goal A", "Current Goal B"],
  });

  // Verification fails if any field is missing or mismatched
  assert.deepEqual(
    migrationHelpers.verifyDestination(
      { ...plan.expectedAfter, department: "WRONG" },
      plan.expectedAfter
    ),
    ["department"]
  );
  // Verification passes when all expected fields match (idempotent repeat)
  assert.deepEqual(
    migrationHelpers.verifyDestination(plan.expectedAfter, plan.expectedAfter),
    []
  );
  assert.equal(migrationHelpers.valuesEqual(["a", "b"], ["a", "b"]), true);
  assert.equal(migrationHelpers.valuesEqual(["a", "b"], ["b", "a"]), false);
});

