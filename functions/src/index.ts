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
const MAX_REWARDED_TASKS_PER_DAY = 5;
const MAX_REWARDED_CHECKINS_PER_DAY = 8;
const MIN_TASK_AGE_MS = 15_000;
const DAY_MS = 86_400_000;

function parseDateKeyUtc(dateKey: string): Date | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateKey);
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(Date.UTC(year, month - 1, day));
  if (
    date.getUTCFullYear() !== year ||
    date.getUTCMonth() !== month - 1 ||
    date.getUTCDate() !== day
  ) {
    return null;
  }
  return date;
}

function formatDateKeyUtc(date: Date): string {
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, "0");
  const d = String(date.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function isWithinTimezoneWindow(dateKey: string, now: Date = new Date()): boolean {
  const target = parseDateKeyUtc(dateKey);
  if (!target) return false;
  const todayUtc = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  const diffDays = Math.abs(target.getTime() - todayUtc.getTime()) / DAY_MS;
  return diffDays <= 1;
}

function computeVerifiedStreakFromDateKeys(
  dateKeys: Set<string>,
  anchorDateKey: string
): number {
  const anchor = parseDateKeyUtc(anchorDateKey);
  if (!anchor) return 0;
  let cursor = new Date(anchor.getTime());
  if (!dateKeys.has(formatDateKeyUtc(cursor))) {
    cursor = new Date(cursor.getTime() - DAY_MS);
    if (!dateKeys.has(formatDateKeyUtc(cursor))) {
      return 0;
    }
  }
  let streak = 0;
  while (dateKeys.has(formatDateKeyUtc(cursor)) && streak < 3650) {
    streak++;
    cursor = new Date(cursor.getTime() - DAY_MS);
  }
  return streak;
}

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

async function computeTodayXpSummary(
  tx: Transaction,
  uid: string
): Promise<{ totalXp: number; taskCount: number; checkInCount: number }> {
  const ledgerQuery = db
    .collection("users")
    .doc(uid)
    .collection("xp_ledger")
    .where("createdAt", ">=", startOfTodayUtc());
  const snap = await tx.get(ledgerQuery);
  let totalXp = 0;
  let taskCount = 0;
  let checkInCount = 0;
  for (const doc of snap.docs) {
    const delta = doc.get("xpDelta");
    const st = String(doc.get("sourceType") ?? "");
    if (typeof delta === "number" && delta > 0) {
      totalXp += delta;
      if (st === "TASK") taskCount++;
      if (st === "CHECKIN") checkInCount++;
    }
  }
  return { totalXp, taskCount, checkInCount };
}

async function isCollegeAdminForUser(
  request: { auth?: { uid: string; token?: Record<string, unknown> } },
  collegeId: string
): Promise<boolean> {
  const uid = request.auth?.uid;
  if (!uid || !collegeId) return false;
  if (await isCallerAdmin(request)) return true;
  if (request.auth?.token?.collegeAdminId === collegeId) return true;
  const colSnap = await db.collection("colleges").doc(collegeId).get();
  if (!colSnap.exists) return false;
  const organisers = colSnap.get("organiserUids");
  return Array.isArray(organisers) && organisers.includes(uid);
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

// --- 1. AWARD VERIFIED XP & COINS (Trustworthy Activity Records + Idempotency + Daily Caps) ---
export const awardActivityXp = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const sourceType = String(request.data?.sourceType ?? "").trim().toUpperCase();
  const sourceId = sanitizeId(request.data?.sourceId, "sourceId");

  if (!["CHECKIN", "TASK", "STREAK", "CHALLENGE"].includes(sourceType)) {
    throw new HttpsError("invalid-argument", "Unsupported XP source type.");
  }

  const userRef = db.collection("users").doc(uid);
  const now = new Date();

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    const profileData = userSnap.data() ?? {};

    let authoritativeXp = 0;
    let authoritativeCoins = 0;
    let description = "";
    let canonicalSourceId = sourceId;
    let eventHabitId = "";
    let eventDateKey = "";

    // Daily summary check before writing
    const daily = await computeTodayXpSummary(tx, uid);

    if (sourceType === "TASK") {
      if (daily.taskCount >= MAX_REWARDED_TASKS_PER_DAY) {
        return {
          awarded: false,
          xpAdded: 0,
          coinsAdded: 0,
          newLevel: Number(profileData.level ?? 1),
          reason: `Daily rewarded task limit (${MAX_REWARDED_TASKS_PER_DAY}) reached.`,
        };
      }
      const taskRef = userRef.collection("tasks").doc(sourceId);
      const taskSnap = await tx.get(taskRef);
      if (!taskSnap.exists || taskSnap.get("completed") !== true) {
        throw new HttpsError("failed-precondition", "Task is not completed.");
      }
      const createdAtTs = taskSnap.get("createdAt") as Timestamp | undefined;
      if (!createdAtTs || typeof createdAtTs.toMillis !== "function") {
        throw new HttpsError("failed-precondition", "Task creation timestamp is missing.");
      }
      const taskAgeMs = now.getTime() - createdAtTs.toMillis();
      if (taskAgeMs < MIN_TASK_AGE_MS) {
        throw new HttpsError(
          "failed-precondition",
          "Task was just created. Please wait a moment before claiming XP."
        );
      }
      authoritativeXp = XP_PER_TASK;
      authoritativeCoins = COINS_PER_TASK;
      description = `Task done: ${String(taskSnap.get("title") ?? "Task").slice(0, 120)}`;
    } else if (sourceType === "CHECKIN") {
      if (daily.checkInCount >= MAX_REWARDED_CHECKINS_PER_DAY) {
        return {
          awarded: false,
          xpAdded: 0,
          coinsAdded: 0,
          newLevel: Number(profileData.level ?? 1),
          reason: `Daily rewarded habit check-in limit (${MAX_REWARDED_CHECKINS_PER_DAY}) reached.`,
        };
      }
      const checkInRef = userRef.collection("checkins").doc(sourceId);
      const checkInSnap = await tx.get(checkInRef);
      if (!checkInSnap.exists || checkInSnap.get("status") !== "COMPLETED") {
        throw new HttpsError("failed-precondition", "Habit check-in is not completed.");
      }
      const checkInCreatedAt = checkInSnap.get("createdAt") as Timestamp | undefined;
      if (!checkInCreatedAt || typeof checkInCreatedAt.toMillis !== "function") {
        throw new HttpsError("failed-precondition", "Check-in server timestamp is missing.");
      }
      const habitId = sanitizeId(checkInSnap.get("habitId"), "habitId");
      const dateKey = String(checkInSnap.get("dateKey") ?? "").trim();
      if (!isWithinTimezoneWindow(dateKey, now)) {
        throw new HttpsError(
          "failed-precondition",
          "Check-in date is outside the valid reward window."
        );
      }
      const habitSnap = await tx.get(userRef.collection("habits").doc(habitId));
      if (!habitSnap.exists) {
        throw new HttpsError("not-found", "Associated habit does not exist.");
      }
      if (habitSnap.get("archived") === true || habitSnap.get("paused") === true) {
        throw new HttpsError("failed-precondition", "Paused or archived habits cannot earn XP.");
      }
      const loggedValue = Number(checkInSnap.get("loggedValue") ?? 0);
      const reduceGoal = habitSnap.get("reduceGoal") === true;
      const targetValue = Number(habitSnap.get("targetValue") ?? 1);
      const minValue = Number(habitSnap.get("minCompletionValue") ?? 1);
      if (!Number.isFinite(loggedValue) || !Number.isFinite(targetValue) || targetValue <= 0) {
        throw new HttpsError("failed-precondition", "Invalid habit or check-in value.");
      }
      const meetsRule = reduceGoal
        ? loggedValue >= 0 && loggedValue <= targetValue
        : loggedValue >= minValue;
      if (!meetsRule) {
        throw new HttpsError(
          "failed-precondition",
          "Check-in logged value does not satisfy the habit completion rule."
        );
      }
      // Canonical idempotency key derived strictly from (habitId, dateKey)
      canonicalSourceId = `${habitId}_${dateKey}`;
      eventHabitId = habitId;
      eventDateKey = dateKey;
      authoritativeXp = XP_PER_HABIT_CHECKIN;
      authoritativeCoins = COINS_PER_HABIT;
      description = `Completed habit check-in (${dateKey})`;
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
      if (!habitSnap.exists) {
        throw new HttpsError("not-found", "Associated habit not found.");
      }
      // NEVER trust client-writable habit.bestStreak; compute strictly from server-only activity_events
      const verifiedEventsQuery = userRef
        .collection("activity_events")
        .where("sourceType", "==", "CHECKIN")
        .where("habitId", "==", habitId);
      const verifiedEventsSnap = await tx.get(verifiedEventsQuery);
      const dateKeys = new Set<string>();
      for (const doc of verifiedEventsSnap.docs) {
        const dk = doc.get("dateKey");
        if (typeof dk === "string" && dk.length === 10) {
          dateKeys.add(dk);
        }
      }
      const verifiedStreak = computeVerifiedStreakFromDateKeys(dateKeys, formatDateKeyUtc(now));
      if (verifiedStreak < milestone) {
        throw new HttpsError(
          "failed-precondition",
          `Verified streak (${verifiedStreak}d) has not reached the ${milestone}-day milestone.`
        );
      }
      eventHabitId = habitId;
      authoritativeXp = XP_STREAK_BONUS;
      authoritativeCoins = COINS_PER_STREAK;
      description = `${milestone}-day verified streak milestone`;
    } else if (sourceType === "CHALLENGE") {
      const memSnap = await tx.get(userRef.collection("challenge_memberships").doc(sourceId));
      if (
        !memSnap.exists ||
        memSnap.get("status") !== "COMPLETED" ||
        memSnap.get("completionVerified") !== true
      ) {
        throw new HttpsError(
          "failed-precondition",
          "Challenge completion has not been verified by the server."
        );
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

    const entryId = `${sourceType}_${canonicalSourceId}`.slice(0, 120);
    const ledgerRef = userRef.collection("xp_ledger").doc(entryId);
    const eventRef = userRef.collection("activity_events").doc(entryId);

    const [existingLedger, existingEvent] = await Promise.all([
      tx.get(ledgerRef),
      tx.get(eventRef),
    ]);
    if (existingLedger.exists || existingEvent.exists) {
      return {
        awarded: false,
        xpAdded: 0,
        coinsAdded: 0,
        newLevel: Number(profileData.level ?? 1),
        reason: "Already rewarded for this activity (duplicate XP prevented).",
      };
    }

    const remainingCap = Math.max(0, DAILY_XP_CAP - daily.totalXp);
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

    tx.create(eventRef, {
      userId: uid,
      sourceType,
      sourceId: canonicalSourceId,
      ...(eventHabitId ? { habitId: eventHabitId } : {}),
      ...(eventDateKey ? { dateKey: eventDateKey } : {}),
      verifiedAt: FieldValue.serverTimestamp(),
    });

    tx.create(ledgerRef, {
      userId: uid,
      sourceType,
      sourceId: canonicalSourceId,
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

// --- 3. RECORD VERIFIED CHALLENGE PROGRESS & EVIDENCE SUBMISSIONS ---
export const recordChallengeProgress = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const challengeId = sanitizeId(request.data?.challengeId, "challengeId");
  const rawDelta = Number(request.data?.delta ?? 0);
  const evidenceNote =
    typeof request.data?.evidenceNote === "string"
      ? request.data.evidenceNote.trim().slice(0, 400)
      : "";
  const now = new Date();
  const sourceDateKey =
    typeof request.data?.dateKey === "string" && /^\d{4}-\d{2}-\d{2}$/.test(request.data.dateKey.trim())
      ? request.data.dateKey.trim()
      : formatDateKeyUtc(now);
  if (!isWithinTimezoneWindow(sourceDateKey, now)) {
    throw new HttpsError(
      "failed-precondition",
      "Challenge progress date is outside the valid daily window."
    );
  }

  if (!Number.isInteger(rawDelta) || rawDelta <= 0 || rawDelta > 1000) {
    throw new HttpsError("invalid-argument", "Progress delta must be a positive integer (1..1000).");
  }

  const userRef = db.collection("users").doc(uid);
  const memRef = userRef.collection("challenge_memberships").doc(challengeId);
  const challengeRef = db.collection("challenges").doc(challengeId);
  const dayEventRef = userRef
    .collection("activity_events")
    .doc(`CHALLENGE_DAY_${challengeId}_${sourceDateKey}`.slice(0, 128));
  const submissionId = `${challengeId}_${uid}_${sourceDateKey}`.slice(0, 128);
  const subRef = db.collection("evidence_submissions").doc(submissionId);

  return db.runTransaction(async (tx) => {
    // All reads strictly before any writes
    const [memSnap, challengeSnap, userSnap, dayEventSnap, existingSub] = await Promise.all([
      tx.get(memRef),
      tx.get(challengeRef),
      tx.get(userRef),
      tx.get(dayEventRef),
      tx.get(subRef),
    ]);
    if (!memSnap.exists) {
      throw new HttpsError("not-found", "Join the challenge before logging progress.");
    }
    const memData = memSnap.data() ?? {};
    if (memData.status === "PENDING_REVIEW") {
      throw new HttpsError(
        "already-exists",
        "You already have a submission awaiting review for this challenge."
      );
    }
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
    const challengeTitle = challengeSnap.exists
      ? String(challengeSnap.get("title") ?? challengeId).slice(0, 120)
      : challengeId;
    const creatorId = challengeSnap.exists
      ? String(challengeSnap.get("creatorId") ?? "platform")
      : "platform";
    const collegeId = challengeSnap.exists
      ? String(challengeSnap.get("collegeId") ?? "")
      : "";

    if (targetValue <= 0) {
      throw new HttpsError("not-found", "Challenge definition not found.");
    }

    const isSessionBased = unit.toLowerCase() === "sessions";
    // Prevent duplicate daily submissions for session-based challenges via server-only event marker
    if (
      isSessionBased &&
      (memData.lastContributedDateKey === sourceDateKey || dayEventSnap.exists)
    ) {
      throw new HttpsError("already-exists", "Session progress already logged for today.");
    }

    const prevProgress = Number(memData.currentProgress ?? 0);
    const boundedDelta = isSessionBased ? 1 : rawDelta;

    // EVIDENCE, FRIEND, and ORGANISER modes NEVER self-complete — they create a PENDING_REVIEW record.
    if (verificationMode !== "SELF") {
      if (verificationMode === "EVIDENCE" && evidenceNote.length < 10) {
        throw new HttpsError(
          "failed-precondition",
          "This challenge requires an evidence note or proof link (at least 10 characters)."
        );
      }
      if (evidenceNote.length < 3) {
        throw new HttpsError(
          "failed-precondition",
          "Provide a short verification note (at least 3 characters)."
        );
      }
      if (existingSub.exists && existingSub.get("status") === "PENDING_REVIEW") {
        throw new HttpsError(
          "already-exists",
          "A verification submission for today is already pending review."
        );
      }
      if (existingSub.exists && existingSub.get("status") === "APPROVED" && isSessionBased) {
        throw new HttpsError(
          "already-exists",
          "Session progress for today has already been approved."
        );
      }

      const submitterName = String(userSnap.get("displayName") ?? "Student").slice(0, 60);
      tx.set(subRef, {
        submissionId,
        challengeId,
        challengeTitle,
        creatorId,
        collegeId,
        submitterId: uid,
        submitterName,
        verificationMode,
        requestedDelta: boundedDelta,
        unit,
        dateKey: sourceDateKey,
        evidenceNote,
        status: "PENDING_REVIEW",
        reviewerId: "",
        reviewerName: "",
        reviewNote: "",
        reviewedAt: null,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.update(memRef, {
        status: "PENDING_REVIEW",
        pendingSubmissionId: submissionId,
        evidenceNote,
        lastReviewStatus: "PENDING_REVIEW",
        updatedAt: FieldValue.serverTimestamp(),
      });

      return {
        currentProgress: prevProgress,
        targetValue,
        status: "PENDING_REVIEW",
        newlyCompleted: false,
        pendingReview: true,
        submissionId,
      };
    }

    // SELF mode: advance and complete immediately, marking completionVerified = true
    const nextProgress = Math.min(prevProgress + boundedDelta, targetValue);
    const newlyCompleted = nextProgress >= targetValue;
    const nextStatus = newlyCompleted ? "COMPLETED" : "ACTIVE";

    if (isSessionBased) {
      tx.create(dayEventRef, {
        userId: uid,
        sourceType: "CHALLENGE_DAY",
        sourceId: `${challengeId}_${sourceDateKey}`,
        challengeId,
        dateKey: sourceDateKey,
        verifiedAt: FieldValue.serverTimestamp(),
      });
    }

    tx.update(memRef, {
      currentProgress: nextProgress,
      status: nextStatus,
      lastContributedDateKey: sourceDateKey,
      ...(newlyCompleted ? { completionVerified: true } : {}),
      ...(evidenceNote ? { evidenceNote } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return {
      currentProgress: nextProgress,
      targetValue,
      status: nextStatus,
      newlyCompleted,
      pendingReview: false,
      submissionId: "",
    };
  });
});

// --- 3b. REVIEW CHALLENGE EVIDENCE SUBMISSION (No Self-Approval + Atomic Reward) ---
export const reviewChallengeEvidence = onCall({ enforceAppCheck: true }, async (request) => {
  const reviewerUid = requireAuthUid(request);
  const submissionId = sanitizeId(request.data?.submissionId, "submissionId");
  const approve = request.data?.approve === true;
  const reviewNote =
    typeof request.data?.reviewNote === "string"
      ? request.data.reviewNote.trim().slice(0, 400)
      : "";

  const subRef = db.collection("evidence_submissions").doc(submissionId);
  const subPreSnap = await subRef.get();
  if (!subPreSnap.exists) {
    throw new HttpsError("not-found", "Evidence submission not found.");
  }

  const preData = subPreSnap.data() ?? {};
  const submitterId = sanitizeId(preData.submitterId, "submitterId");
  const challengeId = sanitizeId(preData.challengeId, "challengeId");
  const creatorId = String(preData.creatorId ?? "");
  const collegeId = String(preData.collegeId ?? "");
  const verificationMode = String(preData.verificationMode ?? "EVIDENCE");

  // Unconditionally block self-approval / self-review
  if (reviewerUid === submitterId) {
    throw new HttpsError(
      "permission-denied",
      "You cannot review or approve your own challenge submission."
    );
  }

  const callerIsAdmin = await isCallerAdmin(request);
  const callerIsCollegeAdmin = collegeId ? await isCollegeAdminForUser(request, collegeId) : false;
  const callerIsCreator = creatorId !== "" && creatorId === reviewerUid;

  let authorized = callerIsAdmin || callerIsCreator || callerIsCollegeAdmin;
  if (!authorized && (verificationMode === "FRIEND" || verificationMode === "EVIDENCE")) {
    const frSnap = await db.collection("friendships").doc(pairDocId(submitterId, reviewerUid)).get();
    if (frSnap.exists && frSnap.get("status") === "ACCEPTED") {
      authorized = true;
    }
  }
  if (!authorized) {
    throw new HttpsError(
      "permission-denied",
      verificationMode === "ORGANISER"
        ? "Only the challenge organiser, college admin, or global admin can review this submission."
        : "Only an accepted friend, challenge creator, college admin, or global admin can review this submission."
    );
  }

  const reviewerSnap = await db.collection("users").doc(reviewerUid).get();
  const reviewerName = String(reviewerSnap.get("displayName") ?? "Reviewer").slice(0, 60);

  return db.runTransaction(async (tx) => {
    const userRef = db.collection("users").doc(submitterId);
    const memRef = userRef.collection("challenge_memberships").doc(challengeId);
    const entryId = `CHALLENGE_${challengeId}`.slice(0, 120);
    const ledgerRef = userRef.collection("xp_ledger").doc(entryId);
    const eventRef = userRef.collection("activity_events").doc(entryId);

    // ALL reads must execute BEFORE any writes in Firestore transactions.
    const [subSnap, challengeSnap, submitterSnap, memSnap, existingLedger, existingEvent, daily] =
      await Promise.all([
        tx.get(subRef),
        tx.get(db.collection("challenges").doc(challengeId)),
        tx.get(userRef),
        tx.get(memRef),
        tx.get(ledgerRef),
        tx.get(eventRef),
        computeTodayXpSummary(tx, submitterId),
      ]);

    if (!subSnap.exists) {
      throw new HttpsError("not-found", "Evidence submission not found.");
    }
    if (subSnap.get("status") !== "PENDING_REVIEW") {
      throw new HttpsError("already-exists", "This submission has already been reviewed.");
    }
    if (!memSnap.exists) {
      throw new HttpsError("not-found", "Submitter challenge membership not found.");
    }

    const dateKey = String(subSnap.get("dateKey") ?? formatDateKeyUtc(new Date()));
    const unit = String(subSnap.get("unit") ?? challengeSnap.get("unit") ?? "sessions");
    const isSessionBased = unit.toLowerCase() === "sessions";
    const dayEventRef = userRef
      .collection("activity_events")
      .doc(`CHALLENGE_DAY_${challengeId}_${dateKey}`.slice(0, 128));
    const dayEventSnap = isSessionBased && approve ? await tx.get(dayEventRef) : null;

    if (approve && isSessionBased && dayEventSnap?.exists) {
      throw new HttpsError(
        "already-exists",
        "Session progress for this date has already been verified."
      );
    }

    const reviewStatus = approve ? "APPROVED" : "REJECTED";
    tx.update(subRef, {
      status: reviewStatus,
      reviewerId: reviewerUid,
      reviewerName,
      reviewNote,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (!approve) {
      tx.update(memRef, {
        status: "ACTIVE",
        pendingSubmissionId: "",
        lastReviewStatus: "REJECTED",
        lastReviewNote: reviewNote,
        reviewedBy: reviewerUid,
        reviewedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      return {
        ok: true,
        status: "REJECTED",
        newlyCompleted: false,
        xpAdded: 0,
        coinsAdded: 0,
      };
    }

    const starter = STARTER_CHALLENGES[challengeId];
    const targetValue = challengeSnap.exists
      ? Number(challengeSnap.get("targetValue") ?? memSnap.get("targetValue") ?? 1)
      : starter?.targetValue ?? Number(memSnap.get("targetValue") ?? 1);
    const xpReward = challengeSnap.exists
      ? Math.min(Math.max(Number(challengeSnap.get("xpReward") ?? 100), 10), 400)
      : starter?.xpReward ?? 100;
    const coinReward = challengeSnap.exists
      ? Math.min(Math.max(Number(challengeSnap.get("coinReward") ?? 20), 0), 200)
      : starter?.coinReward ?? 20;
    const challengeTitle = challengeSnap.exists
      ? String(challengeSnap.get("title") ?? challengeId).slice(0, 120)
      : challengeId;

    const prevProgress = Number(memSnap.get("currentProgress") ?? 0);
    const delta = isSessionBased ? 1 : Math.max(1, Math.min(Number(subSnap.get("requestedDelta") ?? 1), 1000));
    const nextProgress = Math.min(prevProgress + delta, targetValue);
    const newlyCompleted = nextProgress >= targetValue;
    const nextMemStatus = newlyCompleted ? "COMPLETED" : "ACTIVE";

    if (isSessionBased) {
      tx.create(dayEventRef, {
        userId: submitterId,
        sourceType: "CHALLENGE_DAY",
        sourceId: `${challengeId}_${dateKey}`,
        challengeId,
        dateKey,
        reviewerId: reviewerUid,
        verifiedAt: FieldValue.serverTimestamp(),
      });
    }

    tx.update(memRef, {
      currentProgress: nextProgress,
      status: nextMemStatus,
      lastContributedDateKey: dateKey,
      pendingSubmissionId: "",
      lastReviewStatus: "APPROVED",
      lastReviewNote: reviewNote,
      reviewedBy: reviewerUid,
      reviewedAt: FieldValue.serverTimestamp(),
      ...(newlyCompleted ? { completionVerified: true } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    });

    let xpAdded = 0;
    let coinsAdded = 0;
    if (newlyCompleted && submitterSnap.exists && !existingLedger.exists && !existingEvent.exists) {
      const remainingCap = Math.max(0, DAILY_XP_CAP - daily.totalXp);
      xpAdded = Math.min(xpReward, remainingCap);
      coinsAdded = xpAdded > 0 ? coinReward : 0;
      if (xpAdded > 0 || coinsAdded > 0) {
        const profileData = submitterSnap.data() ?? {};
        const newXp = Number(profileData.xp ?? 0) + xpAdded;
        const newCoins = Number(profileData.coins ?? 0) + coinsAdded;
        const newLevel = levelForXp(newXp);
        tx.create(eventRef, {
          userId: submitterId,
          sourceType: "CHALLENGE",
          sourceId: challengeId,
          reviewerId: reviewerUid,
          verifiedAt: FieldValue.serverTimestamp(),
        });
        tx.create(ledgerRef, {
          userId: submitterId,
          sourceType: "CHALLENGE",
          sourceId: challengeId,
          description: `Verified challenge: ${challengeTitle}`.slice(0, 200),
          xpDelta: xpAdded,
          coinDelta: coinsAdded,
          createdAt: FieldValue.serverTimestamp(),
        });
        tx.update(userRef, {
          xp: newXp,
          level: newLevel,
          coins: newCoins,
          updatedAt: FieldValue.serverTimestamp(),
        });
        await syncLeaderboardProjection(tx, submitterId, profileData, newXp, newLevel);
      }
    }

    return {
      ok: true,
      status: "APPROVED",
      currentProgress: nextProgress,
      targetValue,
      newlyCompleted,
      xpAdded,
      coinsAdded,
    };
  });
});

// --- 4. LEAVE COLLEGE MEMBERSHIP (Joining requires verified admin approval!) ---
export const setCollegeMembership = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const collegeIdRaw = request.data?.collegeId;
  const joining = collegeIdRaw !== null && collegeIdRaw !== undefined && String(collegeIdRaw).trim() !== "";
  if (joining) {
    throw new HttpsError(
      "permission-denied",
      "Selecting a college cannot directly verify membership. Submit a membership verification request instead."
    );
  }

  const userRef = db.collection("users").doc(uid);

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    const prevCollegeId = String(userSnap.get("verifiedCollegeId") ?? "");
    if (!prevCollegeId) {
      return { ok: true, verifiedCollegeId: "" };
    }

    const prevRef = db.collection("colleges").doc(prevCollegeId);
    const prevSnap = await tx.get(prevRef);
    if (prevSnap.exists && Number(prevSnap.get("memberCount") ?? 0) > 0) {
      tx.update(prevRef, {
        memberCount: FieldValue.increment(-1),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    tx.update(userRef, {
      verifiedCollegeId: "",
      selectedCollegeId: "",
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { ok: true, verifiedCollegeId: "" };
  });
});

// --- 4b. REQUEST COLLEGE MEMBERSHIP VERIFICATION ---
export const requestCollegeMembership = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = requireAuthUid(request);
  const collegeId = sanitizeId(request.data?.collegeId, "collegeId");
  const studentNote =
    typeof request.data?.studentNote === "string"
      ? request.data.studentNote.trim().slice(0, 400)
      : "";

  const userRef = db.collection("users").doc(uid);
  const collegeRef = db.collection("colleges").doc(collegeId);
  const reqId = `${collegeId}_${uid}`.slice(0, 128);
  const reqRef = db.collection("college_membership_requests").doc(reqId);

  return db.runTransaction(async (tx) => {
    const [userSnap, collegeSnap, existingReq] = await Promise.all([
      tx.get(userRef),
      tx.get(collegeRef),
      tx.get(reqRef),
    ]);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User profile not found.");
    }
    if (!collegeSnap.exists || collegeSnap.get("verified") !== true) {
      throw new HttpsError("failed-precondition", "Selected college is not verified.");
    }
    if (String(userSnap.get("verifiedCollegeId") ?? "") === collegeId) {
      return { ok: true, requestId: reqId, status: "APPROVED" };
    }
    if (existingReq.exists && existingReq.get("status") === "PENDING") {
      return { ok: true, requestId: reqId, status: "PENDING" };
    }

    const collegeName = String(collegeSnap.get("name") ?? "").slice(0, 80);
    const userName = String(userSnap.get("displayName") ?? "Student").slice(0, 60);

    tx.set(reqRef, {
      requestId: reqId,
      userId: uid,
      userName,
      collegeId,
      collegeName,
      studentNote,
      status: "PENDING",
      reviewedBy: "",
      reviewNote: "",
      reviewedAt: null,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    // Only record unverified selection — NEVER set verifiedCollegeId or increment memberCount!
    tx.update(userRef, {
      selectedCollegeId: collegeId,
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { ok: true, requestId: reqId, status: "PENDING" };
  });
});

// --- 4c. REVIEW COLLEGE MEMBERSHIP REQUEST (Admin or Scoped College Admin) ---
export const reviewCollegeMembershipRequest = onCall({ enforceAppCheck: true }, async (request) => {
  const actorUid = requireAuthUid(request);
  const requestId = sanitizeId(request.data?.requestId, "requestId");
  const approve = request.data?.approve === true;
  const reviewNote =
    typeof request.data?.reviewNote === "string"
      ? request.data.reviewNote.trim().slice(0, 400)
      : "";

  const reqRef = db.collection("college_membership_requests").doc(requestId);
  const preSnap = await reqRef.get();
  if (!preSnap.exists) {
    throw new HttpsError("not-found", "College membership request not found.");
  }

  const targetUid = sanitizeId(preSnap.get("userId"), "userId");
  const collegeId = sanitizeId(preSnap.get("collegeId"), "collegeId");
  const globalAdmin = await isCallerAdmin(request);
  const scopedAdmin = await isCollegeAdminForUser(request, collegeId);

  if (!scopedAdmin) {
    throw new HttpsError(
      "permission-denied",
      "Only a global admin or authorised admin of this college can review membership requests."
    );
  }
  if (actorUid === targetUid && !globalAdmin) {
    throw new HttpsError("permission-denied", "You cannot approve your own membership request.");
  }

  return db.runTransaction(async (tx) => {
    // ALL reads strictly before any writes
    const [reqSnap, userSnap, collegeSnap] = await Promise.all([
      tx.get(reqRef),
      tx.get(db.collection("users").doc(targetUid)),
      tx.get(db.collection("colleges").doc(collegeId)),
    ]);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "College membership request not found.");
    }
    if (reqSnap.get("status") !== "PENDING") {
      throw new HttpsError("already-exists", "Membership request has already been reviewed.");
    }
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Target user profile not found.");
    }

    const prevCollegeId = String(userSnap.get("verifiedCollegeId") ?? "");
    const shouldSwitchCollege = approve && prevCollegeId !== collegeId;
    const prevRef =
      shouldSwitchCollege && prevCollegeId
        ? db.collection("colleges").doc(prevCollegeId)
        : null;
    const prevSnap = prevRef ? await tx.get(prevRef) : null;

    if (approve && (!collegeSnap.exists || collegeSnap.get("verified") !== true)) {
      throw new HttpsError("failed-precondition", "College is no longer verified.");
    }

    const nextStatus = approve ? "APPROVED" : "REJECTED";
    tx.update(reqRef, {
      status: nextStatus,
      reviewedBy: actorUid,
      reviewNote,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (approve) {
      if (shouldSwitchCollege) {
        if (prevRef && prevSnap?.exists && Number(prevSnap.get("memberCount") ?? 0) > 0) {
          tx.update(prevRef, {
            memberCount: FieldValue.increment(-1),
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
        tx.update(db.collection("colleges").doc(collegeId), {
          memberCount: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      const collegeName = String(collegeSnap.get("name") ?? "").slice(0, 80);
      tx.update(db.collection("users").doc(targetUid), {
        verifiedCollegeId: collegeId,
        selectedCollegeId: collegeId,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.set(
        db.collection("users").doc(targetUid).collection("private").doc("academic"),
        {
          userId: targetUid,
          collegeName,
          updatedAt: FieldValue.serverTimestamp(),
          createdAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    tx.create(db.collection("audit_logs").doc(), {
      actorId: actorUid,
      actorEmail: String(request.auth?.token?.email ?? actorUid),
      action: `COLLEGE_MEMBERSHIP_${nextStatus}`,
      targetType: "COLLEGE_MEMBERSHIP_REQUEST",
      targetId: requestId,
      details: `${nextStatus} membership for user ${targetUid} in college ${collegeId}`,
      createdAt: FieldValue.serverTimestamp(),
    });

    return { ok: true, status: nextStatus, verifiedCollegeId: approve ? collegeId : "" };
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
  const status = approve ? "APPROVED" : "REJECTED";

  // Perform PENDING check, self-approval block, and DB transition BEFORE mutating Auth custom claims.
  const { targetUid, collegeId } = await db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Organiser request not found.");
    }
    if (reqSnap.get("status") !== "PENDING") {
      throw new HttpsError("already-exists", "Organiser request has already been reviewed.");
    }
    const reqData = reqSnap.data() ?? {};
    const tUid = sanitizeId(reqData.userId, "userId");
    const cId = sanitizeId(reqData.collegeId, "collegeId");
    if (adminUid === tUid) {
      throw new HttpsError("permission-denied", "You cannot review your own organiser request.");
    }

    const userRef = db.collection("users").doc(tUid);
    const collegeRef = db.collection("colleges").doc(cId);
    const [userSnap, collegeSnap] = await Promise.all([
      tx.get(userRef),
      tx.get(collegeRef),
    ]);
    if (approve && !collegeSnap.exists) {
      throw new HttpsError("not-found", "Associated college does not exist.");
    }
    if (approve && !userSnap.exists) {
      throw new HttpsError("not-found", "Target user profile not found.");
    }

    tx.update(reqRef, {
      status,
      reviewedBy: adminUid,
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (approve) {
      tx.update(userRef, {
        role: "ORGANISER",
        verifiedCollegeId: cId,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(collegeRef, {
        organiserUids: FieldValue.arrayUnion(tUid),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: `ORGANISER_${status}`,
      targetType: "ORGANISER_REQUEST",
      targetId: requestId,
      details: `${status} organiser request for college ${cId}`,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { targetUid: tUid, collegeId: cId };
  });

  if (approve) {
    const targetUser = await authAdmin.getUser(targetUid);
    await authAdmin.setCustomUserClaims(targetUid, {
      ...(targetUser.customClaims ?? {}),
      organiser: true,
      collegeAdminId: collegeId,
    });
  }

  return { ok: true, status };
});

// --- 6b. TRUSTED CAMPUS VERIFICATION REQUEST REVIEW (Global Admin Only) ---
export const reviewCampusRequest = onCall({ enforceAppCheck: true }, async (request) => {
  const adminUid = await requireAdmin(request);
  const requestId = sanitizeId(request.data?.requestId, "requestId");
  const approve = request.data?.approve === true;
  const reviewNote =
    typeof request.data?.reviewNote === "string"
      ? request.data.reviewNote.trim().slice(0, 400)
      : "";

  const reqRef = db.collection("campus_requests").doc(requestId);
  const nextStatus = approve ? "APPROVED" : "REJECTED";

  return db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Campus verification request not found.");
    }
    if (reqSnap.get("status") !== "PENDING") {
      throw new HttpsError("already-exists", "Campus request has already been reviewed.");
    }

    const reqData = reqSnap.data() ?? {};
    const requesterId = sanitizeId(reqData.requesterId, "requesterId");
    if (adminUid === requesterId) {
      throw new HttpsError("permission-denied", "You cannot approve or reject your own campus request.");
    }

    const requesterRef = db.collection("users").doc(requesterId);
    const requesterSnap = approve ? await tx.get(requesterRef) : null;
    const prevCollegeId = approve && requesterSnap?.exists
      ? String(requesterSnap.get("verifiedCollegeId") ?? "")
      : "";
    const prevCollegeRef = prevCollegeId ? db.collection("colleges").doc(prevCollegeId) : null;
    const prevCollegeSnap = prevCollegeRef ? await tx.get(prevCollegeRef) : null;

    tx.update(reqRef, {
      status: nextStatus,
      reviewedBy: adminUid,
      updatedAt: FieldValue.serverTimestamp(),
    });

    let createdCollegeId = "";
    const collegeName = String(reqData.collegeName ?? "").trim().slice(0, 120);
    const city = String(reqData.city ?? "").trim().slice(0, 80);
    if (approve) {
      if (collegeName.length < 2 || city.length < 2) {
        throw new HttpsError("failed-precondition", "Campus name and city are invalid.");
      }
      const departments = Array.isArray(reqData.departments)
        ? reqData.departments.map((d: unknown) => String(d ?? "").trim()).filter(Boolean).slice(0, 30)
        : [];
      const hostels = Array.isArray(reqData.hostels)
        ? reqData.hostels.map((h: unknown) => String(h ?? "").trim()).filter(Boolean).slice(0, 30)
        : [];

      const collegeRef = db.collection("colleges").doc();
      createdCollegeId = collegeRef.id;
      const assignRequester = Boolean(requesterSnap?.exists);

      if (assignRequester && prevCollegeRef && prevCollegeSnap?.exists && Number(prevCollegeSnap.get("memberCount") ?? 0) > 0) {
        tx.update(prevCollegeRef, {
          memberCount: FieldValue.increment(-1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      tx.create(collegeRef, {
        name: collegeName,
        city,
        verified: true,
        memberCount: assignRequester ? 1 : 0,
        departments,
        hostels,
        organiserUids: [],
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (assignRequester) {
        tx.update(requesterRef, {
          verifiedCollegeId: createdCollegeId,
          selectedCollegeId: createdCollegeId,
          updatedAt: FieldValue.serverTimestamp(),
        });
        tx.set(
          requesterRef.collection("private").doc("academic"),
          {
            userId: requesterId,
            collegeName: collegeName.slice(0, 80),
            updatedAt: FieldValue.serverTimestamp(),
            createdAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    }

    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: `CAMPUS_VERIFICATION_${nextStatus}`,
      targetType: "CAMPUS_REQUEST",
      targetId: createdCollegeId || requestId,
      details: `${nextStatus} campus: ${collegeName} (${city})${reviewNote ? ` — ${reviewNote}` : ""}`.slice(0, 400),
      createdAt: FieldValue.serverTimestamp(),
    });

    return { ok: true, status: nextStatus, collegeId: createdCollegeId };
  });
});

// --- 6c. CREATE VERIFIED COLLEGE (Global Admin Only) ---
export const createVerifiedCollege = onCall({ enforceAppCheck: true }, async (request) => {
  const adminUid = await requireAdmin(request);
  const name = typeof request.data?.name === "string" ? request.data.name.trim().slice(0, 120) : "";
  const city = typeof request.data?.city === "string" ? request.data.city.trim().slice(0, 80) : "";
  if (name.length < 2 || city.length < 2) {
    throw new HttpsError("invalid-argument", "College name and city must be at least 2 characters.");
  }
  const departments = Array.isArray(request.data?.departments)
    ? request.data.departments.map((d: unknown) => String(d ?? "").trim().slice(0, 60)).filter(Boolean).slice(0, 30)
    : [];
  const hostels = Array.isArray(request.data?.hostels)
    ? request.data.hostels.map((h: unknown) => String(h ?? "").trim().slice(0, 60)).filter(Boolean).slice(0, 30)
    : [];

  const collegeRef = db.collection("colleges").doc();
  await db.runTransaction(async (tx) => {
    tx.create(collegeRef, {
      name,
      city,
      verified: true,
      memberCount: 0,
      departments,
      hostels,
      organiserUids: [],
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: "CREATE_COLLEGE",
      targetType: "COLLEGE",
      targetId: collegeRef.id,
      details: `Added verified campus: ${name} (${city})`.slice(0, 400),
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { ok: true, collegeId: collegeRef.id };
});

// --- 6d. DELETE VERIFIED COLLEGE (Global Admin Only) ---
export const deleteVerifiedCollege = onCall({ enforceAppCheck: true }, async (request) => {
  const adminUid = await requireAdmin(request);
  const collegeId = sanitizeId(request.data?.collegeId, "collegeId");
  const collegeRef = db.collection("colleges").doc(collegeId);

  await db.runTransaction(async (tx) => {
    const colSnap = await tx.get(collegeRef);
    if (!colSnap.exists) {
      throw new HttpsError("not-found", "College not found.");
    }
    const collegeName = String(colSnap.get("name") ?? collegeId).slice(0, 120);
    tx.delete(collegeRef);
    tx.create(db.collection("audit_logs").doc(), {
      actorId: adminUid,
      actorEmail: String(request.auth?.token?.email ?? adminUid),
      action: "REMOVE_COLLEGE",
      targetType: "COLLEGE",
      targetId: collegeId,
      details: `Removed campus: ${collegeName}`.slice(0, 400),
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { ok: true, collegeId };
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
