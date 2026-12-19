/**
 * Safe, repeatable, non-destructive migration script for public-profile privacy protection.
 *
 * Moves legacy academic/personal fields (`collegeName`, `department`, `hostel`,
 * `academicYear`, `goals`) from `/users/{uid}` into `/users/{uid}/private/academic`
 * WITHOUT overwriting any newer non-empty values already in `private/academic`.
 * Verifies every expected field and value in the destination document before
 * deleting legacy root fields. Also synchronizes `/leaderboards/{uid}`.
 *
 * Usage:
 *   node functions/scripts/migrate-private-profiles.js             # dry run (default)
 *   node functions/scripts/migrate-private-profiles.js --apply     # apply changes
 *
 * Note: Never run automatically during CI/builds. Always run dry-run first and inspect output.
 */
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-habitque-d8232390-a8cb-4824-ad6e-b5d4ba8fc796";
const LEGACY_FIELDS = [
  "collegeName",
  "department",
  "hostel",
  "academicYear",
  "goals",
];
const APPLY = process.argv.includes("--apply");

function isEmptyValue(val) {
  return (
    val === undefined ||
    val === null ||
    (typeof val === "string" && val.trim() === "") ||
    (Array.isArray(val) && val.length === 0)
  );
}

function valuesEqual(a, b) {
  if (a === b) return true;
  if (Array.isArray(a) && Array.isArray(b)) {
    if (a.length !== b.length) return false;
    return a.every((v, i) => v === b[i]);
  }
  return JSON.stringify(a) === JSON.stringify(b);
}

function computeMigrationPlan(uid, rootData, existingAcademic) {
  const presentLegacy = LEGACY_FIELDS.filter((field) => field in rootData);
  const expectedAfter = {};
  const toWrite = {};
  const preservedNewer = [];

  for (const field of presentLegacy) {
    const existingVal = existingAcademic[field];
    const legacyVal = rootData[field];
    if (isEmptyValue(existingVal) && legacyVal !== undefined && legacyVal !== null) {
      toWrite[field] = legacyVal;
      expectedAfter[field] = legacyVal;
    } else if (!isEmptyValue(existingVal)) {
      // Preserve newer/existing private value untouched
      expectedAfter[field] = existingVal;
      preservedNewer.push(field);
    }
  }

  return { presentLegacy, toWrite, expectedAfter, preservedNewer };
}

function verifyDestination(destData, expectedAfter) {
  const mismatches = [];
  for (const [field, expectedVal] of Object.entries(expectedAfter)) {
    if (!valuesEqual(destData[field], expectedVal)) {
      mismatches.push(field);
    }
  }
  return mismatches;
}

async function main() {
  const { initializeApp, applicationDefault } = require("firebase-admin/app");
  const { getFirestore, FieldValue } = require("firebase-admin/firestore");

  initializeApp({ credential: applicationDefault() });
  const db = getFirestore(DATABASE_ID);

  console.log(
    `[migrate-private-profiles] database=${DATABASE_ID} mode=${APPLY ? "APPLY" : "DRY_RUN"}`
  );

  const stats = {
    scanned: 0,
    alreadyClean: 0,
    migrated: 0,
    wouldMigrate: 0,
    preservedFields: 0,
    leaderboardsUpdated: 0,
    leaderboardsRemoved: 0,
    errors: 0,
  };
  const failedUids = [];
  let lastDoc = null;

  while (true) {
    let query = db.collection("users").orderBy("__name__").limit(200);
    if (lastDoc) query = query.startAfter(lastDoc);
    const snap = await query.get();
    if (snap.empty) break;

    for (const userDoc of snap.docs) {
      stats.scanned++;
      const uid = userDoc.id;
      try {
        const data = userDoc.data() || {};
        const presentLegacyCheck = LEGACY_FIELDS.filter((field) => field in data);

        if (presentLegacyCheck.length === 0) {
          stats.alreadyClean++;
        } else {
          const academicRef = userDoc.ref.collection("private").doc("academic");
          const academicSnap = await academicRef.get();
          const existingAcademic = academicSnap.exists ? academicSnap.data() || {} : {};
          const plan = computeMigrationPlan(uid, data, existingAcademic);
          stats.preservedFields += plan.preservedNewer.length;

          if (APPLY) {
            // Step 1: Write/merge private/academic first (preserving newer existing values)
            const mergePayload = {
              userId: uid,
              ...plan.toWrite,
              updatedAt: FieldValue.serverTimestamp(),
              ...(academicSnap.exists ? {} : { createdAt: FieldValue.serverTimestamp() }),
            };
            await academicRef.set(mergePayload, { merge: true });

            // Step 2: Re-read destination and verify EVERY expected field & value
            const verifySnap = await academicRef.get();
            if (!verifySnap.exists) {
              throw new Error(`Destination doc missing after write: users/${uid}/private/academic`);
            }
            const verifyData = verifySnap.data() || {};
            if (verifyData.userId !== uid) {
              throw new Error(`userId mismatch in users/${uid}/private/academic`);
            }
            const mismatches = verifyDestination(verifyData, plan.expectedAfter);
            if (mismatches.length > 0) {
              throw new Error(
                `Field verification failed for users/${uid}/private/academic: [${mismatches.join(",")}]`
              );
            }

            // Step 3: Only after full verification, remove legacy fields from root profile
            const deletes = { updatedAt: FieldValue.serverTimestamp() };
            for (const field of plan.presentLegacy) {
              deletes[field] = FieldValue.delete();
            }
            await userDoc.ref.update(deletes);
            stats.migrated++;
            console.log(
              `MIGRATED users/${uid} copied=[${Object.keys(plan.toWrite).join(",")}] preserved=[${plan.preservedNewer.join(",")}] removedRoot=[${plan.presentLegacy.join(",")}]`
            );
          } else {
            stats.wouldMigrate++;
            console.log(
              `WOULD_MIGRATE users/${uid} wouldCopy=[${Object.keys(plan.toWrite).join(",")}] wouldPreserve=[${plan.preservedNewer.join(",")}] wouldRemoveRoot=[${plan.presentLegacy.join(",")}]`
            );
          }
        }

        // Keep /leaderboards/{uid} strictly non-PII and aligned with latest privacy settings
        const isPublic =
          data.profileVisibility === "PUBLIC" && data.leaderboardOptIn === true;
        const lbRef = db.collection("leaderboards").doc(uid);
        if (isPublic) {
          if (APPLY) {
            await lbRef.set(
              {
                userId: uid,
                displayName: String(data.displayName || "Student").slice(0, 60),
                username: String(data.username || "student").slice(0, 30),
                avatarColorHex: String(data.avatarColorHex || "#0D9488").slice(0, 20),
                avatarIcon: String(data.avatarIcon || "shield").slice(0, 40),
                xp: Number(data.xp || 0),
                level: Number(data.level || 1),
                profileVisibility: "PUBLIC",
                leaderboardOptIn: true,
                updatedAt: FieldValue.serverTimestamp(),
              },
              { merge: true }
            );
          }
          stats.leaderboardsUpdated++;
        } else {
          if (APPLY) {
            await lbRef.delete().catch(() => undefined);
          }
          stats.leaderboardsRemoved++;
        }
      } catch (userErr) {
        stats.errors++;
        failedUids.push(uid);
        console.error(
          `ERROR users/${uid}: ${userErr && userErr.message ? userErr.message : userErr}`
        );
      }
    }

    lastDoc = snap.docs[snap.docs.length - 1];
    if (snap.size < 200) break;
  }

  console.log(
    `[migrate-private-profiles] summary mode=${APPLY ? "APPLY" : "DRY_RUN"} ` +
      `scanned=${stats.scanned} alreadyClean=${stats.alreadyClean} ` +
      `migrated=${stats.migrated} wouldMigrate=${stats.wouldMigrate} ` +
      `preservedFields=${stats.preservedFields} ` +
      `leaderboardsUpdated=${stats.leaderboardsUpdated} leaderboardsRemoved=${stats.leaderboardsRemoved} ` +
      `errors=${stats.errors}`
  );
  if (failedUids.length > 0) {
    console.error(`[migrate-private-profiles] failedUids=[${failedUids.join(",")}]`);
    process.exitCode = 1;
  }
}

if (require.main === module) {
  main().catch((err) => {
    console.error("[migrate-private-profiles] fatal:", err);
    process.exit(1);
  });
}

module.exports = {
  LEGACY_FIELDS,
  isEmptyValue,
  valuesEqual,
  computeMigrationPlan,
  verifyDestination,
};
