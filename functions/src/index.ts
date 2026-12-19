import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import {
  FieldValue,
  Timestamp,
  getFirestore,
  type Transaction,
} from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onDocumentWritten } from "firebase-functions/v2/firestore";

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-habitque-d8232390-a8cb-4824-ad6e-b5d4ba8fc796";

const db = getFirestore(DATABASE_ID);
const authAdmin = getAuth();

// --- AUTHORITATIVE SERVER-SIDE CATALOGS (mirrors PlatformCatalogs.kt) ---
const DAILY_XP_CAP = 300;
const XP_PER_TASK = 20;
const XP_PER_HABIT_CHECKIN = 25;
const XP_STREAK_BONUS = 40;
const COINS_PER_TASK = 4;
const COINS_PER_HABIT = 5;
const COINS_PER_STREAK = 10;
const STREAK_MILESTONES = new Set([3, 7, 14, 30]);

interface RewardSpec {
  id: string;
  title: string;
  coinCost: number;
  virtualOnly: boolean;
}

const VIRTUAL_REWARDS: Record<string, RewardSpec> = {
  rwd_crest_emerald: {
    id: "rwd_crest_emerald",
    title: "Emerald Scholar Crest",
    coinCost: 20,
    virtualOnly: true,
  },
  rwd_crest_gold: {
    id: "rwd_crest_gold",
    title: "Golden Streak Crown",
    coinCost: 50,
    virtualOnly: true,
  },
  rwd_theme_aurora: {
    id: "rwd_theme_aurora",
    title: "Aurora Focus Badge",
    coinCost: 80,
    virtualOnly: true,
  },
  rwd_title_architect: {
    id: "rwd_title_architect",
    title: "\"Habit Architect\" Title",
    coinCost: 120,
    virtualOnly: true,
  },
};

interface StarterChallengeSpec {
  targetValue: number;
  unit: string;
  xpReward: number;
  coinReward: number;
  verificationMode: "SELF" | "FRIEND" | "EVIDENCE" | "ORGANISER";
}

const STARTER_CHALLENGES: Record<string, StarterChallengeSpec> = {
  plt_7day_study: {
    targetValue: 7,
    unit: "sessions",
    xpReward: 120,
    coinReward: 25,
    verificationMode: "SELF",
  },
  plt_reading_140: {
    targetValue: 140,
    unit: "pages",
    xpReward: 150,
    coinReward: 35,
    verificationMode: "SELF",
  },
  plt_dsa_25: {
    targetValue: 25,
    unit: "questions",
    xpReward: 200,
    coinReward: 50,
    verificationMode: "SELF",
  },
  plt_campus_move: {
    targetValue: 210,
    unit: "minutes",
    xpReward: 180,
    coinReward: 40,
    verificationMode: "SELF",
  },
};

function xpThresholdForLevel(level: number): number {
  if (level <= 1) return 0;
  const n = level - 1;
  return n * 150 + Math.floor((n * (n - 1) * 50) / 2);
}

function levelForXp(xp: number): number {
  let level = 1;
  while (xp >= xpThresholdForLevel(level + 1) && level < 999) {
    level++;
  }
  return level;
}

function sanitizeId(raw: unknown, fieldName: string): string {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", `${fieldName} must be a string.`);
  }
  const clean = raw.trim();
  if (!/^[a-zA-Z0-9_-]{1,128}$/.test(clean)) {
    throw new HttpsError("invalid-argument", `${fieldName} contains invalid characters.`);
  }
  return clean;
}

function requireAuthUid(request: { auth?: { uid: string } }): string {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  return uid;
}

async function isCallerAdmin(request: {
  auth?: { uid: string; token?: Record<string, unknown> };
}): Promise<boolean> {
  const uid = request.auth?.uid;
  if (!uid) return false;
  if (request.auth?.token?.admin === true) return true;
  const adminDoc = await db.collection("admins").doc(uid).get();
  return adminDoc.exists;
}

async function requireAdmin(request: {
  auth?: { uid: string; token?: Record<string, unknown> };
}): Promise<string> {
  const uid = requireAuthUid(request);
  if (!(await isCallerAdmin(request))) {
    throw new HttpsError("permission-denied", "Administrator role required.");
  }
  return uid;
}

function startOfTodayUtc(): Timestamp {
  const now = new Date();
  const start = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  return Timestamp.fromDate(start);
}

async function computeTodayEarnedXp(tx: Transaction, uid: string): Promise<number> {
  const ledgerQuery = db
    .collection("users")
    .doc(uid)
    .collection("xp_ledger")
    .where("createdAt", ">=", startOfTodayUtc());
  const snap = await tx.get(ledgerQuery);
  let total = 0;
  for (const doc of snap.docs) {
    const delta = doc.get("xpDelta");
    if (typeof delta === "number" && delta > 0) {
      total += delta;
    }
  }
  return total;
}

async function syncLeaderboardProjection(
  tx: Transaction,
  uid: string,
  profileData: Record<string, unknown>,
  xp: number,
  level: number
): Promise<void> {
  const visibility = String(profileData.profileVisibility ?? "PRIVATE");
  const optIn = profileData.leaderboardOptIn === true;
  const lbRef = db.collection("leaderboards").doc(uid);

  if (visibility === "PUBLIC" && optIn) {
    tx.set(
      lbRef,
      {
        userId: uid,
        displayName: String(profileData.displayName ?? "Student").slice(0, 60),
        username: String(profileData.username ?? "student").slice(0, 30),
        avatarColorHex: String(profileData.avatarColorHex ?? "#0D9488").slice(0, 20),
        avatarIcon: String(profileData.avatarIcon ?? "shield").slice(0, 40),
        xp,
        level,
        profileVisibility: visibility,
        leaderboardOptIn: optIn,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  } else {
    tx.delete(lbRef);
  }
}

function pairDocId(a: string, b: string): string {
  return a < b ? `${a}_${b}` : `${b}_${a}`;
}

// --- 1. AWARD VERIFIED XP & COINS (Transaction + Idempotency + Daily Cap) ---
export const awardActivityXp = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const sourceType = String(request.data?.sourceType ?? "").trim().toUpperCase();
  const sourceId = sanitizeId(request.data?.sourceId, "sourceId");

  if (!["CHECKIN", "TASK", "STREAK", "CHALLENGE"].includes(sourceType)) {
    throw new HttpsError("invalid-argument", "Unsupported XP source type.");
  }

  const entryId = `${sourceType}_${sourceId}`.slice(0, 120);
  const userRef = db.collection("users").doc(uid);
  const ledgerRef = userRef.collection("xp_ledger").doc(entryId);

  return db.runTransaction(async (tx) => {
    const existingLedger = await tx.get(ledgerRef);
    if (existingLedger.exists) {
      const userSnap = await tx.get(userRef);
      return {
        awarded: false,
        xpAdded: 0,
        coinsAdded: 0,
        newLevel: Number(userSnap.get("level") ?? 1),
        reason: "Already rewarded for this activity (duplicate XP prevented).",
      };
    }

    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    const profileData = userSnap.data() ?? {};

    let authoritativeXp = 0;
    let authoritativeCoins = 0;
    let description = "";

    if (sourceType === "TASK") {
      const taskRef = userRef.collection("tasks").doc(sourceId);
      const taskSnap = await tx.get(taskRef);
      if (!taskSnap.exists || taskSnap.get("completed") !== true) {
        throw new HttpsError("failed-precondition", "Task is not completed.");
      }
      authoritativeXp = XP_PER_TASK;
      authoritativeCoins = COINS_PER_TASK;
      description = `Task done: ${String(taskSnap.get("title") ?? "Task").slice(0, 120)}`;
    } else if (sourceType === "CHECKIN") {
      const checkInRef = userRef.collection("checkins").doc(sourceId);
      const checkInSnap = await tx.get(checkInRef);
      if (!checkInSnap.exists || checkInSnap.get("status") !== "COMPLETED") {
        throw new HttpsError("failed-precondition", "Habit check-in is not completed.");
      }
      authoritativeXp = XP_PER_HABIT_CHECKIN;
      authoritativeCoins = COINS_PER_HABIT;
      description = `Completed habit check-in (${String(checkInSnap.get("dateKey") ?? "")})`;
    } else if (sourceType === "STREAK") {
      const match = /^([a-zA-Z0-9_-]+)_streak_(\d+)$/.exec(sourceId);
      if (!match) {
        throw new HttpsError("invalid-argument", "Invalid streak sourceId format.");
      }
      const habitId = match[1];
      const milestone = Number(match[2]);
      if (!STREAK_MILESTONES.has(milestone)) {
        throw new HttpsError("invalid-argument", "Unsupported streak milestone.");
      }
      const habitSnap = await tx.get(userRef.collection("habits").doc(habitId));
      if (!habitSnap.exists || Number(habitSnap.get("bestStreak") ?? 0) < milestone) {
        throw new HttpsError("failed-precondition", "Streak milestone has not been reached.");
      }
      authoritativeXp = XP_STREAK_BONUS;
      authoritativeCoins = COINS_PER_STREAK;
      description = `${milestone}-day streak milestone`;
    } else if (sourceType === "CHALLENGE") {
      const memSnap = await tx.get(userRef.collection("challenge_memberships").doc(sourceId));
      if (!memSnap.exists || memSnap.get("status") !== "COMPLETED") {
        throw new HttpsError("failed-precondition", "Challenge is not verified as completed.");
      }
      const challengeSnap = await tx.get(db.collection("challenges").doc(sourceId));
      const starter = STARTER_CHALLENGES[sourceId];
      if (challengeSnap.exists) {
        authoritativeXp = Math.min(Math.max(Number(challengeSnap.get("xpReward") ?? 100), 10), 400);
        authoritativeCoins = Math.min(Math.max(Number(challengeSnap.get("coinReward") ?? 20), 0), 200);
        description = `Completed challenge: ${String(challengeSnap.get("title") ?? sourceId).slice(0, 120)}`;
      } else if (starter) {
        authoritativeXp = starter.xpReward;
        authoritativeCoins = starter.coinReward;
        description = `Completed challenge: ${sourceId}`;
      } else {
        throw new HttpsError("not-found", "Authoritative challenge definition not found.");
      }
    }

    const todayEarnedXp = await computeTodayEarnedXp(tx, uid);
    const remainingCap = Math.max(0, DAILY_XP_CAP - todayEarnedXp);
    const xpToAward = Math.min(authoritativeXp, remainingCap);
    const coinsToAward = xpToAward > 0 ? authoritativeCoins : 0;

    if (xpToAward === 0 && coinsToAward === 0) {
      return {
        awarded: false,
        xpAdded: 0,
        coinsAdded: 0,
        newLevel: Number(profileData.level ?? 1),
        reason: `Daily XP cap (${DAILY_XP_CAP} XP) reached for today.`,
      };
    }

    const currentXp = Number(profileData.xp ?? 0);
    const currentCoins = Number(profileData.coins ?? 0);
    const newXp = currentXp + xpToAward;
    const newCoins = currentCoins + coinsToAward;
    const newLevel = levelForXp(newXp);

    tx.create(ledgerRef, {
      userId: uid,
      sourceType,
      sourceId,
      description: description.slice(0, 200),
      xpDelta: xpToAward,
      coinDelta: coinsToAward,
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.update(userRef, {
      xp: newXp,
      level: newLevel,
      coins: newCoins,
      updatedAt: FieldValue.serverTimestamp(),
    });

    await syncLeaderboardProjection(tx, uid, profileData, newXp, newLevel);

    return {
      awarded: true,
      xpAdded: xpToAward,
      coinsAdded: coinsToAward,
      newLevel,
      reason: `+${xpToAward} XP & +${coinsToAward} Coins earned!`,
    };
  });
});

// --- 2. REDEEM VIRTUAL REWARD (Server-Side Cost Lookup + Atomic Debit) ---
export const redeemReward = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const rewardId = sanitizeId(request.data?.rewardId, "rewardId");
  const reward = VIRTUAL_REWARDS[rewardId];
  if (!reward) {
    throw new HttpsError("not-found", "Unknown virtual reward item.");
  }

  const userRef = db.collection("users").doc(uid);
  const redemptionRef = userRef.collection("redemptions").doc(reward.id);
  const ledgerRef = userRef.collection("xp_ledger").doc(`REWARD_REDEEM_${reward.id}`);

  return db.runTransaction(async (tx) => {
    const [userSnap, existingRedemption] = await Promise.all([
      tx.get(userRef),
      tx.get(redemptionRef),
    ]);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    if (existingRedemption.exists) {
      throw new HttpsError("already-exists", "Reward already redeemed.");
    }

    const coins = Number(userSnap.get("coins") ?? 0);
    const unlocked = Array.isArray(userSnap.get("unlockedItems"))
      ? (userSnap.get("unlockedItems") as string[])
      : [];

    if (unlocked.includes(reward.id)) {
      throw new HttpsError("already-exists", "Item already unlocked.");
    }
    if (coins < reward.coinCost) {
      throw new HttpsError(
        "failed-precondition",
        `Not enough virtual coins (${reward.coinCost} needed).`
      );
    }

    tx.create(redemptionRef, {
      userId: uid,
      rewardId: reward.id,
      rewardTitle: reward.title,
      coinCost: reward.coinCost,
      fulfilmentStatus: "CLAIMED",
      virtualOnly: reward.virtualOnly,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.create(ledgerRef, {
      userId: uid,
      sourceType: "REWARD_REDEEM",
      sourceId: reward.id,
      description: `Redeemed ${reward.title}`,
      xpDelta: 0,
      coinDelta: -reward.coinCost,
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.update(userRef, {
      coins: coins - reward.coinCost,
      unlockedItems: [...unlocked, reward.id].slice(0, 50),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { ok: true, rewardId: reward.id, coinsRemaining: coins - reward.coinCost };
  });
});

// --- 3. RECORD VERIFIED CHALLENGE PROGRESS & COMPLETION ---
export const recordChallengeProgress = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const challengeId = sanitizeId(request.data?.challengeId, "challengeId");
  const rawDelta = Number(request.data?.delta ?? 0);
  const evidenceNote =
    typeof request.data?.evidenceNote === "string"
      ? request.data.evidenceNote.trim().slice(0, 400)
      : "";
  const sourceDateKey =
    typeof request.data?.dateKey === "string"
      ? request.data.dateKey.trim().slice(0, 16)
      : new Date().toISOString().slice(0, 10);

  if (!Number.isInteger(rawDelta) || rawDelta <= 0 || rawDelta > 1000) {
    throw new HttpsError("invalid-argument", "Progress delta must be a positive integer (1..1000).");
  }

  const userRef = db.collection("users").doc(uid);
  const memRef = userRef.collection("challenge_memberships").doc(challengeId);
  const challengeRef = db.collection("challenges").doc(challengeId);

  return db.runTransaction(async (tx) => {
    const [memSnap, challengeSnap] = await Promise.all([
      tx.get(memRef),
      tx.get(challengeRef),
    ]);
    if (!memSnap.exists) {
      throw new HttpsError("not-found", "Join the challenge before logging progress.");
    }
    const memData = memSnap.data() ?? {};
    if (memData.status !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "Challenge membership is not active.");
    }

    const starter = STARTER_CHALLENGES[challengeId];
    const targetValue = challengeSnap.exists
      ? Number(challengeSnap.get("targetValue") ?? 1)
      : starter?.targetValue ?? 0;
    const verificationMode = challengeSnap.exists
      ? String(challengeSnap.get("verificationMode") ?? "SELF")
      : starter?.verificationMode ?? "SELF";
    const unit = challengeSnap.exists
      ? String(challengeSnap.get("unit") ?? "sessions")
      : starter?.unit ?? "sessions";

    if (targetValue <= 0) {
      throw new HttpsError("not-found", "Challenge definition not found.");
    }

    // Enforce verification mode rules before accepting progress
    if (verificationMode === "EVIDENCE" && evidenceNote.length < 10) {
      throw new HttpsError(
        "failed-precondition",
        "This challenge requires an evidence note or proof link (at least 10 characters)."
      );
    }
    if (verificationMode === "ORGANISER" || verificationMode === "FRIEND") {
      throw new HttpsError(
        "failed-precondition",
        `This challenge uses ${verificationMode} verification and cannot be self-completed.`
      );
    }

    // Prevent duplicate daily submissions for session-based challenges
    if (unit.toLowerCase() === "sessions" && memData.lastContributedDateKey === sourceDateKey) {
      throw new HttpsError("already-exists", "Session progress already logged for today.");
    }

    const prevProgress = Number(memData.currentProgress ?? 0);
    const boundedDelta = unit.toLowerCase() === "sessions" ? 1 : rawDelta;
    const nextProgress = Math.min(prevProgress + boundedDelta, targetValue);
    const newlyCompleted = nextProgress >= targetValue;
    const nextStatus = newlyCompleted ? "COMPLETED" : "ACTIVE";

    tx.update(memRef, {
      currentProgress: nextProgress,
      status: nextStatus,
      lastContributedDateKey: sourceDateKey,
      ...(evidenceNote ? { evidenceNote } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return {
      currentProgress: nextProgress,
      targetValue,
      status: nextStatus,
      newlyCompleted,
    };
  });
});

// --- 4. ATOMIC COLLEGE MEMBERSHIP & MEMBER COUNT ---
export const setCollegeMembership = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const collegeIdRaw = request.data?.collegeId;
  const joining = collegeIdRaw !== null && collegeIdRaw !== undefined && String(collegeIdRaw).trim() !== "";
  const targetCollegeId = joining ? sanitizeId(collegeIdRaw, "collegeId") : "";

  const userRef = db.collection("users").doc(uid);

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    const prevCollegeId = String(userSnap.get("verifiedCollegeId") ?? "");

    if (prevCollegeId === targetCollegeId) {
      return { ok: true, verifiedCollegeId: targetCollegeId };
    }

    let collegeName = "";
    if (joining) {
      const targetRef = db.collection("colleges").doc(targetCollegeId);
      const targetSnap = await tx.get(targetRef);
      if (!targetSnap.exists || targetSnap.get("verified") !== true) {
        throw new HttpsError("failed-precondition", "College is not verified.");
      }
      collegeName = String(targetSnap.get("name") ?? "").slice(0, 80);
      tx.update(targetRef, {
        memberCount: FieldValue.increment(1),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    if (prevCollegeId) {
      const prevRef = db.collection("colleges").doc(prevCollegeId);
      const prevSnap = await tx.get(prevRef);
      if (prevSnap.exists && Number(prevSnap.get("memberCount") ?? 0) > 0) {
        tx.update(prevRef, {
          memberCount: FieldValue.increment(-1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }

    tx.update(userRef, {
      verifiedCollegeId: targetCollegeId,
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (joining) {
      tx.set(
        userRef.collection("private").doc("academic"),
        {
          userId: uid,
          collegeName,
          updatedAt: FieldValue.serverTimestamp(),
          createdAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    return { ok: true, verifiedCollegeId: targetCollegeId };
  });
});

// --- 5. ADMIN ROLE MANAGEMENT (Custom Claims + Audit Log) ---
export const setUserRole = onCall({ enforceAppCheck: true }, async (request) => {
  const adminUid = await requireAdmin(request);
  const targetUid = sanitizeId(request.data?.targetUid, "targetUid");
  const newRole = String(request.data?.role ?? "").trim().toUpperCase();
  const collegeAdminId =
    typeof request.data?.collegeAdminId === "string"
      ? request.data.collegeAdminId.trim().slice(0, 128)
      : "";

  if (!["STUDENT", "ORGANISER", "ADMIN"].includes(newRole)) {
    throw new HttpsError("invalid-argument", "Invalid role value.");
  }

  const targetUser = await authAdmin.getUser(targetUid);
  const nextClaims = {
    ...(targetUser.customClaims ?? {}),
    admin: newRole === "ADMIN",
    organiser: newRole === "ORGANISER",
    ...(newRole === "ORGANISER" && collegeAdminId ? { collegeAdminId } : { collegeAdminId: null }),
  };
  await authAdmin.setCustomUserClaims(targetUid, nextClaims);

  await db.runTransaction(async (tx) => {
    tx.update(db.collection("users").doc(targetUid), {
      role: newRole,
      ...(collegeAdminId ? { verifiedCollegeId: collegeAdminId } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (newRole === "ADMIN") {
      tx.set(db.collection("admins").doc(targetUid), {
        uid: targetUid,
        grantedBy: adminUid,
        grantedAt: FieldValue.serverTimestamp(),
      });
    } else {
      tx.delete(db.collection("admins").doc(targetUid));
    }
    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: `SET_USER_ROLE_${newRole}`,
      targetType: "USER",
      targetId: targetUid,
      details: `Set role to ${newRole}${collegeAdminId ? ` (college=${collegeAdminId})` : ""}`,
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { ok: true, targetUid, role: newRole };
});

// --- 6. ADMIN REVIEW ORGANISER REQUEST (Custom Claims + College Organiser Scope) ---
export const reviewOrganiserRequest = onCall({ enforceAppCheck: true }, async (request) => {
  const adminUid = await requireAdmin(request);
  const requestId = sanitizeId(request.data?.requestId, "requestId");
  const approve = request.data?.approve === true;

  const reqRef = db.collection("organiser_requests").doc(requestId);
  const reqSnap = await reqRef.get();
  if (!reqSnap.exists) {
    throw new HttpsError("not-found", "Organiser request not found.");
  }
  const reqData = reqSnap.data() ?? {};
  const targetUid = sanitizeId(reqData.userId, "userId");
  const collegeId = sanitizeId(reqData.collegeId, "collegeId");
  const status = approve ? "APPROVED" : "REJECTED";

  if (approve) {
    const targetUser = await authAdmin.getUser(targetUid);
    await authAdmin.setCustomUserClaims(targetUid, {
      ...(targetUser.customClaims ?? {}),
      organiser: true,
      collegeAdminId: collegeId,
    });
  }

  await db.runTransaction(async (tx) => {
    tx.update(reqRef, {
      status,
      reviewedBy: adminUid,
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (approve) {
      tx.update(db.collection("users").doc(targetUid), {
        role: "ORGANISER",
        verifiedCollegeId: collegeId,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(db.collection("colleges").doc(collegeId), {
        organiserUids: FieldValue.arrayUnion(targetUid),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: `ORGANISER_${status}`,
      targetType: "ORGANISER_REQUEST",
      targetId: requestId,
      details: `${status} organiser request for college ${collegeId}`,
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { ok: true, status };
});

// --- 7. SYNC NON-PII LEADERBOARD PROJECTION ON PROFILE VISIBILITY CHANGES ---
export const onUserProfileUpdated = onDocumentWritten(
  { document: "users/{userId}", database: DATABASE_ID },
  async (event) => {
    const uid = event.params.userId;
    const afterData = event.data?.after.data();
    const lbRef = db.collection("leaderboards").doc(uid);

    if (!afterData || afterData.profileVisibility !== "PUBLIC" || afterData.leaderboardOptIn !== true) {
      await lbRef.delete().catch(() => undefined);
      return;
    }

    await lbRef.set(
      {
        userId: uid,
        displayName: String(afterData.displayName ?? "Student").slice(0, 60),
        username: String(afterData.username ?? "student").slice(0, 30),
        avatarColorHex: String(afterData.avatarColorHex ?? "#0D9488").slice(0, 20),
        avatarIcon: String(afterData.avatarIcon ?? "shield").slice(0, 40),
        xp: Number(afterData.xp ?? 0),
        level: Number(afterData.level ?? 1),
        profileVisibility: String(afterData.profileVisibility),
        leaderboardOptIn: true,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
);

// --- 8. MAINTAIN SHARED GROUP LINKS FOR `GROUPS` VISIBILITY ENFORCEMENT ---
export const onGroupMembershipWritten = onDocumentWritten(
  { document: "groups/{groupId}", database: DATABASE_ID },
  async (event) => {
    const groupId = event.params.groupId;
    const beforeMembers = new Set<string>(
      Array.isArray(event.data?.before.data()?.memberIds)
        ? (event.data?.before.data()?.memberIds as string[])
        : []
    );
    const afterMembers = new Set<string>(
      Array.isArray(event.data?.after.data()?.memberIds)
        ? (event.data?.after.data()?.memberIds as string[])
        : []
    );

    const allMembers = [...new Set([...beforeMembers, ...afterMembers])];
    const batch = db.batch();
    let ops = 0;

    for (let i = 0; i < allMembers.length; i++) {
      for (let j = i + 1; j < allMembers.length; j++) {
        const a = allMembers[i];
        const b = allMembers[j];
        const wasTogether = beforeMembers.has(a) && beforeMembers.has(b);
        const isTogether = afterMembers.has(a) && afterMembers.has(b);
        if (wasTogether === isTogether) continue;
        const linkRef = db.collection("group_links").doc(pairDocId(a, b));
        if (isTogether) {
          batch.set(
            linkRef,
            { groupIds: FieldValue.arrayUnion(groupId), updatedAt: FieldValue.serverTimestamp() },
            { merge: true }
          );
          ops++;
        } else {
          batch.set(
            linkRef,
            { groupIds: FieldValue.arrayRemove(groupId), updatedAt: FieldValue.serverTimestamp() },
            { merge: true }
          );
          ops++;
        }
      }
    }

    if (ops > 0) {
      await batch.commit();
    }
  }
);
