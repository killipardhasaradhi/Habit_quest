package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_META_PREFS = "habitquest_appcheck_meta"
private const val HARNESS_TOKEN_SET_KEY = "has_harness_debug_token"

/**
 * Debug-only App Check provider installer. Supports harness debug token injection
 * and falls back to reCAPTCHA Enterprise when launched normally on a device.
 */
@SuppressLint("ApplySharedPref")
internal fun installAppCheckProvider(appContext: Context, intent: Intent?) {
    val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val debugPrefs = appContext.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    val metaPrefs = appContext.getSharedPreferences(HARNESS_META_PREFS, Context.MODE_PRIVATE)

    if (!debugToken.isNullOrEmpty()) {
        debugPrefs.edit()
            .putString(DEBUG_SECRET_KEY, debugToken)
            .commit()
        metaPrefs.edit()
            .putBoolean(HARNESS_TOKEN_SET_KEY, true)
            .commit()
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "App Check harness debug secret configured and DebugAppCheckProviderFactory installed.")
    } else if (
        metaPrefs.getBoolean(HARNESS_TOKEN_SET_KEY, false) &&
        !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
    ) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "Reusing persisted harness DebugAppCheckProviderFactory.")
    } else {
        if (!installRecaptchaProvider(appContext)) {
            Log.w(TAG, "No debug token or reCAPTCHA site key; falling back to DebugAppCheckProviderFactory.")
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        }
    }
}
