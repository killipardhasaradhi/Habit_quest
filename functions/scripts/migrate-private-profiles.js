/**
 * Safe, non-destructive migration script for Phase 1.1 public-profile privacy protection.
 *
 * Moves legacy academic/personal fields (`collegeName`, `department`, `hostel`,
 * `academicYear`, `goals`) from `/users/{uid}` into `/users/{uid}/private/academic`
 * WITHOUT overwriting any newer non-empty values already in `private/academic`,
 * and ONLY deletes the legacy fields from `/users/{uid}` after verifying the
 * private write succeeded. Also synchronizes `/leaderboards/{uid}`.
 *
 * Usage:
 *   node functions/scripts/migrate-private-profiles.js             # dry run (default)
 *   node functions/scripts/migrate-private-profiles.js --apply     # apply changes
 */
const { initializeApp, applicationDefault } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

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

initializeApp({ credential: applicationDefault() });
const db = getFirestore(DATABASE_ID);

async function main() {
  console.log(
    `[migrate-private-profiles] database=${DATABASE_ID} mode=${APPLY ? "APPLY" : "DRY_RUN"}`
  );

  let scanned = 0;
  let migrated = 0;
  let leaderboardsSynced = 0;
  let lastDoc = null;

  while (true) {
    let query = db.collection("users").orderBy("__name__").limit(200);
    if (lastDoc) query = query.startAfter(lastDoc);
    const snap = await query.get();
    if (snap.empty) break;

    for (const userDoc of snap.docs) {
      scanned++;
      const data = userDoc.data() || {};
      const uid = userDoc.id;

      const presentLegacy = LEGACY_FIELDS.filter((field) => field in data);
      if (presentLegacy.length > 0) {
        const academicRef = userDoc.ref.collection("private").doc("academic");
        const academicSnap = await academicRef.get();
        const existingAcademic = academicSnap.exists ? academicSnap.data() || {} : {};

        const merged = { userId: uid, updatedAt: FieldValue.serverTimestamp() };
        if (!academicSnap.exists) {
          merged.createdAt = FieldValue.serverTimestamp();
        }
        for (const field of LEGACY_FIELDS) {
          const existingVal = existingAcademic[field];
          const legacyVal = data[field];
          const existingIsEmpty =
            existingVal === undefined ||
            existingVal === null ||
            (typeof existingVal === "string" && existingVal.trim() === "") ||
            (Array.isArray(existingVal) && existingVal.length === 0);
          if (existingIsEmpty && legacyVal !== undefined && legacyVal !== null) {
            merged[field] = legacyVal;
          }
        }

        if (APPLY) {
          // Step 1: Write/merge private/academic first
          await academicRef.set(merged, { merge: true });
          // Step 2: Confirm private/academic exists before deleting legacy fields
          const verifySnap = await academicRef.get();
          if (!verifySnap.exists) {
            throw new Error(`Verification failed for users/${uid}/private/academic`);
          }
          // Step 3: Remove legacy fields from root public profile doc
          const deletes = { updatedAt: FieldValue.serverTimestamp() };
          for (const field of presentLegacy) {
            deletes[field] = FieldValue.delete();
          }
          await userDoc.ref.update(deletes);
        }
        migrated++;
        console.log(
          `${APPLY ? "MIGRATED" : "WOULD_MIGRATE"} users/${uid} fields=[${presentLegacy.join(",")}]`
        );
      }

      // Keep /leaderboards/{uid} strictly non-PII and aligned with privacy settings
      const isPublic =
        data.profileVisibility === "PUBLIC" && data.leaderboardOptIn === true;
      const lbRef = db.collection("leaderboards").doc(uid);
      if (APPLY) {
        if (isPublic) {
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
          leaderboardsSynced++;
        } else {
          await lbRef.delete().catch(() => undefined);
        }
      }
    }

    lastDoc = snap.docs[snap.docs.length - 1];
    if (snap.size < 200) break;
  }

  console.log(
    `[migrate-private-profiles] complete: scanned=${scanned} migrated=${migrated} leaderboardsSynced=${leaderboardsSynced}`
  );
}

main().catch((err) => {
  console.error("[migrate-private-profiles] error:", err);
  process.exit(1);
});
