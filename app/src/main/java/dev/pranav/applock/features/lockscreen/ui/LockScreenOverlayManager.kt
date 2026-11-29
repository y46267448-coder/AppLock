package dev.pranav.applock.features.lockscreen.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.pranav.applock.R
import dev.pranav.applock.core.utils.appLockRepository
import dev.pranav.applock.data.repository.PreferencesRepository
import dev.pranav.applock.services.AppLockManager
import dev.pranav.applock.ui.theme.AppLockTheme
import kotlinx.coroutines.delay

@SuppressLint("ViewConstructor")
class LockScreenOverlayManager(private val context: Context):
    LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner, OnBackPressedDispatcherOwner {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null

    // Lifecycle setup
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private var isStateRestored = false

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override val onBackPressedDispatcher = OnBackPressedDispatcher {
        removeOverlay()
    }

    fun showOverlay(
        lockedPackageName: String,
        triggeringPackageName: String,
        onUnlock: () -> Unit,
        onExit: () -> Unit
    ) {
        if (composeView != null) return

        if (!isStateRestored) {
            savedStateRegistryController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            isStateRestored = true
        }

        composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@LockScreenOverlayManager)
            setViewTreeSavedStateRegistryOwner(this@LockScreenOverlayManager)
            setViewTreeViewModelStoreOwner(this@LockScreenOverlayManager)

            setContent {
                CompositionLocalProvider(
                    LocalOnBackPressedDispatcherOwner provides this@LockScreenOverlayManager
                ) {
                    AppLockTheme {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            val appLockRepository = context.appLockRepository()
                            val appName = try {
                                val pm = context.packageManager
                                pm.getApplicationLabel(pm.getApplicationInfo(lockedPackageName, 0))
                                    .toString()
                            } catch (_: Exception) {
                                "App"
                            }

                            val parentalControls = appLockRepository.parentalControls

                            fun parentalBlockMessage(): String? {
                                if (!parentalControls.isParentalControlsEnabled()) return null
                                val remaining = parentalControls.getLockoutRemainingMillis()
                                if (remaining > 0) {
                                    return context.getString(
                                        R.string.parental_lockout_toast,
                                        (remaining + 999) / 1000
                                    )
                                }
                                if (parentalControls.isScheduleRestrictionActive()) {
                                    return context.getString(R.string.parental_schedule_active_message)
                                }
                                return null
                            }

                            val onPinAttemptCallback = { pin: String ->
                                val blockMessage = parentalBlockMessage()
                                if (blockMessage != null) {
                                    Toast.makeText(context, blockMessage, Toast.LENGTH_SHORT).show()
                                    false
                                } else {
                                    val isValid = appLockRepository.validatePassword(pin)
                                    if (isValid) {
                                        parentalControls.resetFailedAttempts()
                                        onUnlock()
                                        removeOverlay()
                                    } else if (parentalControls.isParentalControlsEnabled()) {
                                        parentalControls.registerFailedAttempt()
                                    }
                                    isValid
                                }
                            }

                            val onPatternAttemptCallback = { pattern: String ->
                                val blockMessage = parentalBlockMessage()
                                if (blockMessage != null) {
                                    Toast.makeText(context, blockMessage, Toast.LENGTH_SHORT).show()
                                    false
                                } else {
                                    val isValid = appLockRepository.validatePattern(pattern)
                                    if (isValid) {
                                        parentalControls.resetFailedAttempts()
                                        onUnlock()
                                        removeOverlay()
                                    } else if (parentalControls.isParentalControlsEnabled()) {
                                        parentalControls.registerFailedAttempt()
                                    }
                                    isValid
                                }
                            }

                            fun launchBiometricAuth() {
                                val blockMessage = parentalBlockMessage()
                                if (blockMessage != null) {
                                    Toast.makeText(context, blockMessage, Toast.LENGTH_SHORT).show()
                                    return
                                }
                                val intent = Intent(
                                    context,
                                    TransparentBiometricActivity::class.java
                                ).apply {
                                    flags =
                                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
                                    putExtra("locked_package", lockedPackageName)
                                }
                                AppLockManager.reportBiometricAuthStarted()
                                removeOverlay()
                                context.startActivity(intent)
                            }

                            var blockedMessage by remember {
                                mutableStateOf(parentalBlockMessage())
                            }
                            LaunchedEffect(Unit) {
                                while (true) {
                                    delay(15_000)
                                    blockedMessage = parentalBlockMessage()
                                }
                            }

                            val unlockBlockedNow = blockedMessage != null

                            BackHandler {
                                onExit()
                                removeOverlay()
                            }

                            val lockType = appLockRepository.getLockType()

                            when (lockType) {
                                PreferencesRepository.LOCK_TYPE_PATTERN -> {
                                    PatternLockScreen(
                                        fromMainActivity = false,
                                        showCloseButton = true,
                                        onClose = {
                                            onExit()
                                            removeOverlay()
                                        },
                                        lockedAppName = appName,
                                        triggeringPackageName = triggeringPackageName,
                                        onPatternAttempt = onPatternAttemptCallback,
                                        onBiometricAuth = { launchBiometricAuth() },
                                        parentalBlockMessage = blockedMessage
                                    )
                                }

                                PreferencesRepository.LOCK_TYPE_PASSWORD -> {
                                    AlphanumericPasswordOverlayScreen(
                                        showBiometricButton = appLockRepository.isBiometricAuthEnabled() && !unlockBlockedNow,
                                        fromMainActivity = false,
                                        showCloseButton = true,
                                        onClose = {
                                            onExit()
                                            removeOverlay()
                                        },
                                        lockedAppName = appName,
                                        triggeringPackageName = triggeringPackageName,
                                        onAuthSuccess = {
                                            onUnlock()
                                            removeOverlay()
                                        },
                                        onBiometricAuth = { launchBiometricAuth() },
                                        onPasswordAttempt = onPinAttemptCallback,
                                        parentalBlockMessage = blockedMessage
                                    )
                                }

                                else -> {
                                    PinPasswordOverlayScreen(
                                        showBiometricButton = appLockRepository.isBiometricAuthEnabled() && !unlockBlockedNow,
                                        fromMainActivity = false,
                                        showCloseButton = true,
                                        onClose = {
                                            onExit()
                                            removeOverlay()
                                        },
                                        lockedAppName = appName,
                                        triggeringPackageName = triggeringPackageName,
                                        onAuthSuccess = {
                                            onUnlock()
                                            removeOverlay()
                                        },
                                        onBiometricAuth = { launchBiometricAuth() },
                                        onPinAttempt = onPinAttemptCallback,
                                        parentalBlockMessage = blockedMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Window Layout Parameters
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SECURE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Respect brightness setting
            if (context.appLockRepository().shouldUseMaxBrightness()) {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            }
        }

        composeView?.isFocusableInTouchMode = true
        composeView?.requestFocus()

        //// Block Back Button
        //composeView?.setOnKeyListener { _, keyCode, event ->
        //    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
        //        val intent = Intent(Intent.ACTION_MAIN).apply {
        //            addCategory(Intent.CATEGORY_HOME)
        //            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        //        }
        //        context.startActivity(intent)
        //
        //        removeOverlay()
        //        return@setOnKeyListener true
        //    }
        //    false
        //}

        try {
            windowManager.addView(composeView, params)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun removeOverlay() {
        composeView?.let {
            try {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                windowManager.removeView(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            composeView = null
        }
    }
}
