package com.salahlock.app.verification

import org.junit.Assert.assertEquals
import org.junit.Test

class VerificationMethodTest {
    @Test fun freshInstallDefaultsToSwipe() {
        assertEquals(VerificationMethod.SWIPE, VerificationMethod.resolve(null, onboardingDone = false))
    }

    @Test fun upgradedInstallWithoutKeyPreservesTextBehavior() {
        assertEquals(VerificationMethod.TEXT, VerificationMethod.resolve(null, onboardingDone = true))
    }

    @Test fun explicitSelectionsSurviveRecreation() {
        assertEquals(VerificationMethod.SWIPE, VerificationMethod.resolve("SWIPE", onboardingDone = true))
        assertEquals(VerificationMethod.TEXT, VerificationMethod.resolve("TEXT", onboardingDone = false))
    }

    @Test fun legacyMethodsMigrateToSupportedTextOption() {
        assertEquals(VerificationMethod.TEXT, VerificationMethod.fromString("VOICE"))
        assertEquals(VerificationMethod.TEXT, VerificationMethod.fromString("ASK_EVERY_TIME"))
        assertEquals(VerificationMethod.TEXT, VerificationMethod.fromString("CAMERA_DISABLED"))
    }
}
