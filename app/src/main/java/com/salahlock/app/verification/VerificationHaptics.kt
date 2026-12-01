package com.salahlock.app.verification

enum class VerificationHapticKind {
    LIGHT,
    MEDIUM,
    SUCCESS;

    companion object {
        /** The third swipe deliberately has no threshold haptic; success waits for Room. */
        fun forAcceptedSwipe(completedBefore: Int): VerificationHapticKind? = when (completedBefore) {
            0 -> LIGHT
            1 -> MEDIUM
            else -> null
        }
    }
}

data class VerificationHapticEvent(
    val id: Long,
    val kind: VerificationHapticKind,
)
