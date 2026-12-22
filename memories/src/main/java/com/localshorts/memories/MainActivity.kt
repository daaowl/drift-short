package com.localshorts.memories

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.localshorts.memories.ui.MemoriesRoot

/** FragmentActivity is needed for the system unlock prompt. */
class MainActivity : FragmentActivity() {
    private val vm: MemoriesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        hideFromRecents(vm.lockEnabled)
        setContent {
            MemoriesRoot(vm, onUnlock = ::unlock, onToggleLock = ::toggleLock)
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.onLeave()
    }

    private fun canVerify() =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    private fun unlock() {
        if (canVerify()) {
            verify("Unlock Memories") { vm.unlock() }
        } else {
            // The phone's own screen lock was removed: there is nothing left to check against
            vm.unlock()
        }
    }

    /** Both directions ask first, so nobody can switch the lock off on a phone left open. */
    private fun toggleLock(on: Boolean) {
        when {
            canVerify() -> verify(if (on) "Turn on app lock" else "Turn off app lock") { setLock(on) }
            on -> vm.toast("Set a screen lock on your phone first")
            else -> setLock(false)
        }
    }

    private fun setLock(on: Boolean) {
        vm.setLock(on)
        hideFromRecents(on)
    }

    /** With the lock on, the app switcher shows a blank card instead of the last page (Android 13+). */
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
    }

    private fun verify(title: String, onSuccess: () -> Unit) {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Use your fingerprint, face, or screen lock")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build(),
        )
    }
}
