package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log

private const val TAG = "AppCheckInit"

/**
 * Release-only App Check provider installer.
 * Strictly prohibits DebugAppCheckProviderFactory and fails closed if reCAPTCHA is unconfigured.
 */
internal fun installAppCheckProvider(appContext: Context, @Suppress("UNUSED_PARAMETER") intent: Intent?) {
    if (!installRecaptchaProvider(appContext)) {
        Log.e(
            TAG,
            "Release App Check provider could not be installed: configure recaptcha_site_key in Firebase Console."
        )
    }
}
