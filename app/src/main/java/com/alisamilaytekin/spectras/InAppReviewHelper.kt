package com.alisamilaytekin.spectras

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Respectful, delight-moment Google Play In-App Review helper.
 * Triggers only after the user has genuinely enjoyed saving or sharing photos,
 * with a strict 30-day cooldown and lifetime cap, and safely no-ops on devices
 * without Google Play Services.
 */
internal object InAppReviewHelper {
    private const val TAG = "InAppReviewHelper"
    private const val PREFS_NAME = "SpectrasReviewPrefs"
    private const val KEY_SAVED_COUNT = "saved_photo_count"
    private const val KEY_LAST_PROMPT_MS = "last_review_prompt_ms"
    private const val KEY_PROMPT_COUNT = "review_prompt_count"
    private const val KEY_PENDING_AFTER_SHARE = "pending_after_share"

    private const val MIN_SAVES_NORMAL = 3
    private const val MIN_SAVES_AFTER_SHARE = 2
    private const val MAX_LIFETIME_PROMPTS = 3
    private const val COOLDOWN_MS = 30L * 24L * 60L * 60L * 1000L

    private val mainHandler = Handler(Looper.getMainLooper())

    fun recordSuccessfulSave(context: Context, launchedShareSheet: Boolean = false) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val newCount = prefs.getInt(KEY_SAVED_COUNT, 0) + 1
            val editor = prefs.edit().putInt(KEY_SAVED_COUNT, newCount)
            if (launchedShareSheet) {
                if (newCount >= MIN_SAVES_AFTER_SHARE && canPromptByQuota(prefs)) {
                    editor.putBoolean(KEY_PENDING_AFTER_SHARE, true)
                }
                editor.apply()
                return
            }
            editor.apply()

            if (newCount >= MIN_SAVES_NORMAL && canPromptByQuota(prefs)) {
                val activity = findActivity(context) ?: return
                scheduleReviewLaunch(activity, prefs, delayMs = 950L)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "recordSuccessfulSave skipped", t)
        }
    }

    fun maybePromptPendingReview(activity: Activity) {
        try {
            val prefs = activity.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_PENDING_AFTER_SHARE, false)) return
            prefs.edit().putBoolean(KEY_PENDING_AFTER_SHARE, false).apply()
            if (canPromptByQuota(prefs)) {
                scheduleReviewLaunch(activity, prefs, delayMs = 800L)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "maybePromptPendingReview skipped", t)
        }
    }

    fun openPlayStoreListing(context: Context) {
        val pkg = context.packageName
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
        } catch (_: Throwable) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (_: Throwable) {
            }
        }
    }

    private fun canPromptByQuota(prefs: android.content.SharedPreferences): Boolean {
        val promptCount = prefs.getInt(KEY_PROMPT_COUNT, 0)
        if (promptCount >= MAX_LIFETIME_PROMPTS) return false
        val lastPromptMs = prefs.getLong(KEY_LAST_PROMPT_MS, 0L)
        if (lastPromptMs > 0L && (System.currentTimeMillis() - lastPromptMs) < COOLDOWN_MS) {
            return false
        }
        return true
    }

    private fun scheduleReviewLaunch(
        activity: Activity,
        prefs: android.content.SharedPreferences,
        delayMs: Long
    ) {
        mainHandler.postDelayed({
            if (activity.isFinishing || activity.isDestroyed) return@postDelayed
            try {
                val manager = ReviewManagerFactory.create(activity)
                val request = manager.requestReviewFlow()
                request.addOnCompleteListener { task ->
                    if (task.isSuccessful && !activity.isFinishing && !activity.isDestroyed) {
                        val now = System.currentTimeMillis()
                        val nextCount = prefs.getInt(KEY_PROMPT_COUNT, 0) + 1
                        prefs.edit()
                            .putLong(KEY_LAST_PROMPT_MS, now)
                            .putInt(KEY_PROMPT_COUNT, nextCount)
                            .putBoolean(KEY_PENDING_AFTER_SHARE, false)
                            .apply()
                        try {
                            manager.launchReviewFlow(activity, task.result)
                        } catch (t: Throwable) {
                            Log.d(TAG, "launchReviewFlow failed", t)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.d(TAG, "Play Review unavailable", t)
            }
        }, delayMs)
    }

    private fun findActivity(context: Context): Activity? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}
