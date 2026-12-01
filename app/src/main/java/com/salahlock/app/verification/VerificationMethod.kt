package com.salahlock.app.verification

enum class VerificationMethod {
    SWIPE,
    TEXT,
    /** Retained only so an older persisted preference can be read safely. */
    VOICE,
    /** Retained only so an older persisted preference can be read safely. */
    ASK_EVERY_TIME;

    companion object {
        /**
         * Safe deserialization of a persisted value. Any unrecognized string —
         * including legacy values written by older installs, maps to the supported
         * text method instead of crashing or leaving Settings without a selection.
         */
        fun fromString(value: String): VerificationMethod = when (value) {
            SWIPE.name -> SWIPE
            TEXT.name -> TEXT
            // Verification 2.0 exposes Swipe and Text. Existing voice/ask values
            // keep the user's stricter typed confirmation rather than silently
            // changing an established installation to the new gesture default.
            VOICE.name, ASK_EVERY_TIME.name -> TEXT
            else -> TEXT
        }

        /**
         * Missing preferences mean different things for a fresh install and an
         * upgrade. Onboarding is the durable discriminator already present in the
         * app, so upgraded users retain text while new users start with swipe.
         */
        fun resolve(persistedValue: String?, onboardingDone: Boolean): VerificationMethod =
            persistedValue?.let(::fromString)
                ?: if (onboardingDone) TEXT else SWIPE
    }
}
