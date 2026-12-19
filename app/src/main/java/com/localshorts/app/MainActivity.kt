package com.localshorts.app

import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings as SystemSettings
import android.util.Rational
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.localshorts.app.ui.HollowRoot

/** What the open player tells the activity, so it can shrink into a picture-in-picture window. */
interface PipSource {
    /** Width / height of the video on screen, or null while unknown. */
    fun aspect(): Rational?
    fun isPlaying(): Boolean
    fun togglePlay()
    /** False while the player is opening, closing or editing a thumbnail. */
    fun canEnter(): Boolean
    /** The small window was swiped away: stop, so reopening the app doesn't blast sound. */
    fun onDismissed()
}

/**
 * Single activity. FragmentActivity is needed for the system unlock prompt.
 * Screenshots and screen recording are always allowed: FLAG_SECURE is never set.
 *
 * App lock asks once per fresh start of the app: after it was swiped away, closed by the system,
 * or the phone was turned off. Switching to another app and back does not ask again.
 */
class MainActivity : FragmentActivity() {
    /** True while the app lock screen should cover the content. */
    val locked = mutableStateOf(false)
    private var lockEnabled = false
    private var authInProgress = false
    /** Kept for callers that open system screens; with per-start locking it has nothing to do. */
    var suppressNextLock = false

    /** True while the app is shown in the small picture-in-picture window. */
    val inPip = mutableStateOf(false)
    /** Set by the open player; null when no video is open. */
    var pipSource: PipSource? = null
        set(value) {
            field = value
            updatePip()
        }
    /** Mirrors the "Keep playing in a small window" setting. */
    var autoPip = true
        set(value) {
            field = value
            updatePip()
        }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_PIP_TOGGLE) {
                pipSource?.togglePlay()
                updatePip()
            }
        }
    }

    companion object {
        private const val ACTION_PIP_TOGGLE = "com.localshorts.app.PIP_TOGGLE"
        /** Lives as long as the app process. A new process (swiped away, killed, rebooted) starts locked. */
        @Volatile
        private var unlockedThisProcess = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        lockEnabled = getSharedPreferences("lock", MODE_PRIVATE).getBoolean("enabled", false)
        if (lockEnabled && !unlockedThisProcess) locked.value = true
        ContextCompat.registerReceiver(this, pipReceiver, IntentFilter(ACTION_PIP_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            val vm: MainViewModel = viewModel()
            HollowRoot(vm, this)
        }
    }

    override fun onDestroy() {
        unregisterReceiver(pipReceiver)
        super.onDestroy()
    }

    // ------------------------------------------------------------ picture in picture

    /** The phone can show picture-in-picture at all (some Android Go and TV builds can't). */
    fun pipSupported(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /** The user hasn't turned picture-in-picture off for Hollow in Android settings. */
    fun pipAllowed(): Boolean {
        if (!pipSupported()) return false
        val ops = getSystemService(AppOpsManager::class.java) ?: return true
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED || mode == AppOpsManager.MODE_DEFAULT
    }

    /** Opens Android's picture-in-picture page for Hollow, or the app info page if that's missing. */
    fun openPipSettings() {
        val pkg = Uri.fromParts("package", packageName, null)
        val tries = listOf(
            Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", pkg),
            Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )
        for (i in tries) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }

    private fun pipParams(): PictureInPictureParams {
        val src = pipSource
        val playing = src?.isPlaying() == true
        val toggle = RemoteAction(
            Icon.createWithResource(this, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play),
            if (playing) "Pause" else "Play",
            if (playing) "Pause" else "Play",
            PendingIntent.getBroadcast(
                this, 0, Intent(ACTION_PIP_TOGGLE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        val b = PictureInPictureParams.Builder().setActions(listOf(toggle))
        src?.aspect()?.let { b.setAspectRatio(clampAspect(it)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+: swipe home with a video playing and it shrinks smoothly on its own
            b.setAutoEnterEnabled(autoPip && src != null && playing && src.canEnter())
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    /** Android refuses ratios wider than 2.39:1 or taller than 1:2.39. */
    private fun clampAspect(r: Rational): Rational {
        val v = r.toFloat()
        return when {
            v.isNaN() || v <= 0f -> Rational(9, 16)
            v > 2.39f -> Rational(239, 100)
            v < 1f / 2.39f -> Rational(100, 239)
            else -> r
        }
    }

    /** Keeps the small window's ratio, play/pause button and auto-enter in step with the player. */
    fun updatePip() {
        if (!pipSupported()) return
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    /**
     * Shrinks the open video into a small window. From the player's button, explains and opens Android
     * settings when picture-in-picture is turned off for Hollow.
     */
    fun enterPip(fromButton: Boolean): Boolean {
        val src = pipSource ?: return false
        if (!src.canEnter()) return false
        if (!pipSupported()) {
            if (fromButton) Toast.makeText(this, "This phone doesn't support picture-in-picture", Toast.LENGTH_LONG).show()
            return false
        }
        if (!pipAllowed()) {
            if (fromButton) {
                Toast.makeText(this, "Allow picture-in-picture for Hollow, then come back", Toast.LENGTH_LONG).show()
                openPipSettings()
            }
            return false
        }
        return runCatching { enterPictureInPictureMode(pipParams()) }.getOrDefault(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ handles this itself through auto-enter
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val src = pipSource ?: return
        if (autoPip && src.isPlaying()) enterPip(fromButton = false)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        // Leaving PiP while stopped means the window was swiped away, not expanded back
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            pipSource?.onDismissed()
        }
    }

    /** Mirrors the setting into a synchronous store so the lock can engage before the UI loads. */
    fun setLockEnabled(on: Boolean) {
        // Turning the lock on from Settings already passed an unlock, so don't ask again this run.
        // (Only on an off -> on change: at a cold start the lock is already on and must still ask.)
        if (on && !lockEnabled) unlockedThisProcess = true
        lockEnabled = on
        getSharedPreferences("lock", MODE_PRIVATE).edit().putBoolean("enabled", on).apply()
        if (!on) locked.value = false
    }

    fun canUseDeviceAuth(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(onResult: (Boolean) -> Unit = {}) {
        if (authInProgress) return
        if (!canUseDeviceAuth()) {
            // No screen lock on the phone: nothing to verify against, so don't trap the user
            locked.value = false
            onResult(false)
            return
        }
        authInProgress = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                authInProgress = false
                unlockedThisProcess = true
                locked.value = false
                onResult(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                authInProgress = false
                onResult(false)
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Hollow")
            .setSubtitle("Use your fingerprint, face, or screen lock")
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }
}
