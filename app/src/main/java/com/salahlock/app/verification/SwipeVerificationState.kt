package com.salahlock.app.verification

import com.salahlock.app.data.model.PrayerName

enum class SwipeVerificationStage {
    IDLE,
    REMEMBER,
    RECOGNISE,
    REAFFIRM,
    SUBMITTING,
    COMPLETED,
    CANCELLED,
}

data class SwipeVerificationState(
    val prayer: PrayerName,
    val stage: SwipeVerificationStage = SwipeVerificationStage.REMEMBER,
    val completedSwipes: Int = 0,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
) {
    val progress: Float get() = completedSwipes.coerceIn(0, REQUIRED_SWIPES) / REQUIRED_SWIPES.toFloat()

    companion object {
        const val REQUIRED_SWIPES = 3
    }
}

/** Pure transitions. Persistence is deliberately owned by LockViewModel. */
object SwipeVerificationReducer {
    fun initial(prayer: PrayerName) = SwipeVerificationState(prayer = prayer)

    fun acceptSwipe(state: SwipeVerificationState): SwipeVerificationState {
        if (state.isSubmitting || state.stage in terminalStages || state.completedSwipes >= SwipeVerificationState.REQUIRED_SWIPES) {
            return state
        }

        val completed = (state.completedSwipes + 1).coerceAtMost(SwipeVerificationState.REQUIRED_SWIPES)
        return when (completed) {
            1 -> state.copy(stage = SwipeVerificationStage.RECOGNISE, completedSwipes = completed, errorMessage = null)
            2 -> state.copy(stage = SwipeVerificationStage.REAFFIRM, completedSwipes = completed, errorMessage = null)
            else -> state.copy(
                stage = SwipeVerificationStage.SUBMITTING,
                completedSwipes = completed,
                isSubmitting = true,
                errorMessage = null,
            )
        }
    }

    fun submissionSucceeded(state: SwipeVerificationState): SwipeVerificationState =
        if (state.stage == SwipeVerificationStage.CANCELLED) state else state.copy(
            stage = SwipeVerificationStage.COMPLETED,
            isSubmitting = false,
            errorMessage = null,
        )

    fun submissionFailed(state: SwipeVerificationState, message: String): SwipeVerificationState =
        if (state.stage == SwipeVerificationStage.CANCELLED) state else state.copy(
            stage = SwipeVerificationStage.REAFFIRM,
            isSubmitting = false,
            errorMessage = message,
        )

    fun retrySubmission(state: SwipeVerificationState): SwipeVerificationState =
        if (state.stage == SwipeVerificationStage.REAFFIRM &&
            state.completedSwipes == SwipeVerificationState.REQUIRED_SWIPES &&
            state.errorMessage != null
        ) {
            state.copy(stage = SwipeVerificationStage.SUBMITTING, isSubmitting = true, errorMessage = null)
        } else state

    fun cancel(state: SwipeVerificationState): SwipeVerificationState =
        if (state.stage == SwipeVerificationStage.COMPLETED) state else state.copy(
            stage = SwipeVerificationStage.CANCELLED,
            isSubmitting = false,
            errorMessage = null,
        )

    private val terminalStages = setOf(
        SwipeVerificationStage.COMPLETED,
        SwipeVerificationStage.CANCELLED,
    )
}
