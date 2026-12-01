package com.salahlock.app.verification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerificationHapticKindTest {
    @Test fun acceptedSwipeFeedbackIsProgressiveAndStopsAtPersistenceBoundary() {
        assertEquals(VerificationHapticKind.LIGHT, VerificationHapticKind.forAcceptedSwipe(0))
        assertEquals(VerificationHapticKind.MEDIUM, VerificationHapticKind.forAcceptedSwipe(1))
        assertNull("third threshold must wait for committed success", VerificationHapticKind.forAcceptedSwipe(2))
    }
}
