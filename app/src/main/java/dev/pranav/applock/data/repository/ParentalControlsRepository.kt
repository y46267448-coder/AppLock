package dev.pranav.applock.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.pranav.applock.core.utils.SecurityUtils
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Repository for parental control features:
 *  - a weekly schedule (per-day, time-of-day window) during which locked apps
 *    cannot be opened at all, even with the correct code, and
 *  - a timed lockout that engages after too many wrong unlock codes,
 *    with escalating duration for repeated lockouts.
 *
 * All state stays on the device in SharedPreferences, following the same
 * patterns as [PreferencesRepository].
 */
class ParentalControlsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------------
    // Master switch
    // ---------------------------------------------------------------------

    fun setParentalControlsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    fun isParentalControlsEnabled(): Boolean {
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    // ---------------------------------------------------------------------
    // Weekly schedule
    // ---------------------------------------------------------------------

    /**
     * Bitmask of days on which the schedule applies.
     * Bit 0 = Sunday, bit 1 = Monday, ... bit 6 = Saturday.
     */
    fun setScheduleDays(daysBitmask: Int) {
        prefs.edit { putInt(KEY_SCHEDULE_DAYS, daysBitmask and 0b1111111) }
    }

    fun getScheduleDays(): Int = prefs.getInt(KEY_SCHEDULE_DAYS, DEFAULT_SCHEDULE_DAYS)

    /** Start of the blocked window, in minutes of day (0..1439). */
    fun setScheduleStartMinute(minute: Int) {
        prefs.edit { putInt(KEY_SCHEDULE_START, minute.coerceIn(0, MAX_MINUTE_OF_DAY)) }
    }

    fun getScheduleStartMinute(): Int = prefs.getInt(KEY_SCHEDULE_START, DEFAULT_START_MINUTE)

    /** End of the blocked window, in minutes of day (0..1439). */
    fun setScheduleEndMinute(minute: Int) {
        prefs.edit { putInt(KEY_SCHEDULE_END, minute.coerceIn(0, MAX_MINUTE_OF_DAY)) }
    }

    fun getScheduleEndMinute(): Int = prefs.getInt(KEY_SCHEDULE_END, DEFAULT_END_MINUTE)

    /**
     * True when the weekly schedule currently blocks opening locked apps.
     * Windows that wrap past midnight (e.g. 21:00 -> 07:00) are supported.
     */
    fun isScheduleRestrictionActive(calendar: Calendar = Calendar.getInstance()): Boolean {
        if (!isParentalControlsEnabled()) return false

        val days = getScheduleDays()
        if (days == 0) return false

        // Calendar.DAY_OF_WEEK: Sunday = 1 ... Saturday = 7
        val dayBit = 1 shl (calendar.get(Calendar.DAY_OF_WEEK) - 1)
        if (days and dayBit == 0) return false

        val start = getScheduleStartMinute()
        val end = getScheduleEndMinute()
        if (start == end) return false // empty window

        val now = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return if (start < end) {
            now >= start && now < end
        } else {
            // Overnight window (e.g. 21:00 -> 07:00)
            now >= start || now < end
        }
    }

    // ---------------------------------------------------------------------
    // Wrong-code lockout (anti brute-force)
    // ---------------------------------------------------------------------

    fun setMaxFailedAttempts(max: Int) {
        prefs.edit { putInt(KEY_MAX_FAILED_ATTEMPTS, max.coerceIn(1, 100)) }
    }

    fun getMaxFailedAttempts(): Int =
        prefs.getInt(KEY_MAX_FAILED_ATTEMPTS, DEFAULT_MAX_FAILED_ATTEMPTS)

    fun setLockoutDurationSeconds(seconds: Int) {
        prefs.edit {
            putInt(KEY_LOCKOUT_DURATION_SECONDS, seconds.coerceIn(MIN_LOCKOUT_SECONDS, MAX_LOCKOUT_SECONDS))
        }
    }

    fun getLockoutDurationSeconds(): Int =
        prefs.getInt(KEY_LOCKOUT_DURATION_SECONDS, DEFAULT_LOCKOUT_SECONDS)

    /**
     * Registers a wrong unlock attempt. When the configured maximum is
     * reached, a lockout begins. Consecutive lockouts escalate the duration
     * (1x, 2x, 4x, ... capped at 32x and 1 hour).
     */
    fun registerFailedAttempt() {
        val attempts = getFailedAttemptCount() + 1
        if (attempts >= getMaxFailedAttempts()) {
            val escalation = 1 shl getConsecutiveLockouts().coerceAtMost(5)
            val durationSeconds = (getLockoutDurationSeconds().toLong() * escalation)
                .coerceAtMost(TimeUnit.HOURS.toSeconds(1))
            prefs.edit(commit = true) {
                putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + durationSeconds * 1000L)
                putInt(KEY_FAILED_ATTEMPTS, 0)
                putInt(KEY_CONSECUTIVE_LOCKOUTS, getConsecutiveLockouts() + 1)
            }
        } else {
            prefs.edit(commit = true) { putInt(KEY_FAILED_ATTEMPTS, attempts) }
        }
    }

    /** Call after a successful unlock so counters and escalation reset. */
    fun resetFailedAttempts() {
        prefs.edit(commit = true) {
            putInt(KEY_FAILED_ATTEMPTS, 0)
            putInt(KEY_CONSECUTIVE_LOCKOUTS, 0)
        }
    }

    fun getFailedAttemptCount(): Int = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)

    fun getConsecutiveLockouts(): Int = prefs.getInt(KEY_CONSECUTIVE_LOCKOUTS, 0)

    /** Remaining lockout in milliseconds; 0 when no lockout is active. */
    fun getLockoutRemainingMillis(now: Long = System.currentTimeMillis()): Long {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        return if (until > now) until - now else 0L
    }

    fun isCurrentlyLockedOut(): Boolean = getLockoutRemainingMillis() > 0L

    // ---------------------------------------------------------------------
    // Parental passcode (separate from the AppLock unlock code)
    // ---------------------------------------------------------------------

    /**
     * Sets (or replaces) the parental passcode, stored as a salted hash
     * using the same scheme as the AppLock unlock code.
     */
    fun setParentalPasscode(passcode: String) {
        prefs.edit(commit = true) {
            putString(KEY_PARENTAL_PASSCODE, SecurityUtils.hashPassword(passcode))
        }
    }

    fun isParentalPasscodeSet(): Boolean =
        !prefs.getString(KEY_PARENTAL_PASSCODE, null).isNullOrBlank()

    fun validateParentalPasscode(input: String): Boolean {
        val stored = prefs.getString(KEY_PARENTAL_PASSCODE, null) ?: return false
        return SecurityUtils.verifyPassword(SecurityUtils.sanitizePassword(input), stored)
    }

    fun clearParentalPasscode() {
        prefs.edit(commit = true) { remove(KEY_PARENTAL_PASSCODE) }
    }

    companion object {
        private const val PREFS_NAME = "parental_controls_prefs"

        private const val KEY_ENABLED = "parental_controls_enabled"
        private const val KEY_SCHEDULE_DAYS = "schedule_days_bitmask"
        private const val KEY_SCHEDULE_START = "schedule_start_minute"
        private const val KEY_SCHEDULE_END = "schedule_end_minute"
        private const val KEY_MAX_FAILED_ATTEMPTS = "max_failed_attempts"
        private const val KEY_LOCKOUT_DURATION_SECONDS = "lockout_duration_seconds"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempt_count"
        private const val KEY_CONSECUTIVE_LOCKOUTS = "consecutive_lockouts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_timestamp"
        private const val KEY_PARENTAL_PASSCODE = "parental_passcode_hash"

        const val MAX_MINUTE_OF_DAY = 24 * 60 - 1
        const val DEFAULT_SCHEDULE_DAYS = 0b0111110 // Mon-Fri
        const val DEFAULT_START_MINUTE = 9 * 60     // 09:00
        const val DEFAULT_END_MINUTE = 17 * 60      // 17:00
        const val DEFAULT_MAX_FAILED_ATTEMPTS = 5
        const val DEFAULT_LOCKOUT_SECONDS = 60
        const val MIN_LOCKOUT_SECONDS = 30
        const val MAX_LOCKOUT_SECONDS = 30 * 60
    }
}
