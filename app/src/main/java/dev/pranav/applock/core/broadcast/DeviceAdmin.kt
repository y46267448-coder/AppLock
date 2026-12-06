package dev.pranav.applock.core.broadcast

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.pranav.applock.core.utils.blockUninstallForUser
import dev.pranav.applock.core.utils.isShizukuReady
import dev.pranav.applock.core.utils.unblockUninstallForUser

class DeviceAdmin : DeviceAdminReceiver() {
    companion object {
        private const val PREFS_NAME = "dev.pranav.applock.admin_prefs"
        private const val KEY_PASSWORD_VERIFIED = "password_verified"
    }

    override fun onEnabled(context: Context, intent: android.content.Intent) {
        super.onEnabled(context, intent)
        context.getSharedPreferences("app_lock_settings", Context.MODE_PRIVATE).edit {
            putBoolean("anti_uninstall", true)
        }

        val component = ComponentName(context, DeviceAdmin::class.java)

        try {
            // Only a device owner or profile owner may call this; it fails
            // with a SecurityException for a plain device admin.
            getManager(context).setUninstallBlocked(component, context.packageName, true)
        } catch (_: SecurityException) {
            // Fall back to the Shizuku-based block, which has shell-level
            // rights and works without device-owner provisioning.
            if (isShizukuReady()) {
                try {
                    blockUninstallForUser(context.packageName)
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onDisabled(context: Context, intent: android.content.Intent) {
        super.onDisabled(context, intent)
        context.getSharedPreferences("app_lock_settings", Context.MODE_PRIVATE).edit {
            putBoolean("anti_uninstall", false)
        }

        // Lift the uninstall block on AppLock itself when the admin goes
        // away, best-effort through both mechanisms.
        try {
            getManager(context).setUninstallBlocked(
                ComponentName(context, DeviceAdmin::class.java),
                context.packageName,
                false
            )
        } catch (_: Exception) {
        }
        if (isShizukuReady()) {
            try {
                unblockUninstallForUser(context.packageName)
            } catch (_: Exception) {
            }
        }
    }

    fun setPasswordVerified(context: Context, verified: Boolean) {
        getSharedPreferences(context).edit { putBoolean(KEY_PASSWORD_VERIFIED, verified) }
    }

    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
