package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

/**
 * Configures Firebase App Check before any Firestore, Auth, Functions, or AI Logic call.
 *
 * Provider selection is isolated by Gradle source set (`src/debug` vs `src/release`) so
 * `DebugAppCheckProviderFactory` cannot be compiled into or activated by release APKs.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        installAppCheckProvider(appContext, intent)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

internal fun installRecaptchaProvider(context: Context): Boolean {
    val siteKey = runCatching { context.getString(R.string.recaptcha_site_key) }.getOrNull().orEmpty()
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key resource string is missing or blank.")
        return false
    }
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}
