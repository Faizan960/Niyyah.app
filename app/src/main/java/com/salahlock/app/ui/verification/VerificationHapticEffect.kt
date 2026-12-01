package com.salahlock.app.ui.verification

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import com.salahlock.app.verification.VerificationHapticEvent
import com.salahlock.app.verification.VerificationHapticKind

/**
 * Performs one native, system-respecting haptic and immediately acknowledges it.
 * The event remains in LockViewModel until acknowledgement, so recomposition cannot
 * duplicate it and lifecycle recreation cannot silently lose it.
 */
@Composable
fun VerificationHapticEffect(
    event: VerificationHapticEvent?,
    onConsumed: (Long) -> Unit,
) {
    val view = LocalView.current
    LaunchedEffect(event?.id) {
        event ?: return@LaunchedEffect
        view.performVerificationHaptic(event.kind)
        onConsumed(event.id)
    }
}

internal fun View.performVerificationHaptic(kind: VerificationHapticKind): Boolean {
    val constant = when (kind) {
        VerificationHapticKind.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
        VerificationHapticKind.MEDIUM -> HapticFeedbackConstants.CONTEXT_CLICK
        VerificationHapticKind.SUCCESS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
    }
    // No FLAG_IGNORE_GLOBAL_SETTING: Android decides whether haptics are enabled.
    return performHapticFeedback(constant)
}
