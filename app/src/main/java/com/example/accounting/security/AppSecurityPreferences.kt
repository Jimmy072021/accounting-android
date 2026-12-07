package com.example.accounting.security

import android.content.Context

/**
 * 管理本機隱私保護設定（如防截圖 FLAG_SECURE）與使用條款同意紀錄。
 */
object AppSecurityPreferences {

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val KEY_SCREEN_PRIVACY_ENABLED = "screen_privacy_enabled"
    private const val KEY_TERMS_ACCEPTED_VERSION = "terms_accepted_version"
    private const val KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"

    const val CURRENT_TERMS_VERSION = 2

    fun isScreenPrivacyEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SCREEN_PRIVACY_ENABLED, false)
    }

    fun setScreenPrivacyEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCREEN_PRIVACY_ENABLED, enabled)
            .apply()
    }

    fun hasAcceptedCurrentTerms(context: Context): Boolean {
        val acceptedVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TERMS_ACCEPTED_VERSION, 0)
        return acceptedVersion >= CURRENT_TERMS_VERSION
    }

    fun markCurrentTermsAccepted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_TERMS_ACCEPTED_VERSION, CURRENT_TERMS_VERSION)
            .apply()
    }

    fun hasRequestedNotificationPermission(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, false)
    }

    fun markNotificationPermissionRequested(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, true)
            .apply()
    }
}
