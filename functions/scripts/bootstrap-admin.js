/**
 * One-time trusted CLI script to grant admin custom claims + admins/{uid} entry.
 * Run with Application Default Credentials:
 *   GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json \
 *   node functions/scripts/bootstrap-admin.js <FIREBASE_AUTH_UID>
 */
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-habitque-d8232390-a8cb-4824-ad6e-b5d4ba8fc796";

async function main() {
  const uid = process.argv[2];
  if (!uid || !/^[a-zA-Z0-9_-]{1,128}$/.test(uid)) {
    console.error("Usage: node scripts/bootstrap-admin.js <FIREBASE_AUTH_UID>");
    process.exit(1);
  }

  initializeApp();
  const auth = getAuth();
  const db = getFirestore(DATABASE_ID);

  const user = await auth.getUser(uid);
  const existingClaims = user.customClaims || {};
  await auth.setCustomUserClaims(uid, { ...existingClaims, admin: true });

  await db.collection("admins").doc(uid).set(
    {
      uid,
      grantedAt: FieldValue.serverTimestamp(),
      source: "bootstrap-script",
    },
    { merge: true }
  );

  await db.collection("users").doc(uid).set(
    {
      role: "ADMIN",
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await db.collection("audit_logs").add({
    actorId: "system_bootstrap",
    actorEmail: "system_bootstrap",
    action: "BOOTSTRAP_ADMIN",
    targetType: "USER",
    targetId: uid,
    details: `Granted admin custom claim and admins/${uid} registry entry.`,
    createdAt: FieldValue.serverTimestamp(),
  });

  console.log(`Admin privileges granted to UID: ${uid}. User must refresh ID token or sign in again.`);
}

main().catch((err) => {
  console.error("Bootstrap failed:", err);
  process.exit(1);
});
