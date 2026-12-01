package com.salahlock.app.ui.verification

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import com.salahlock.app.theme.MotionTokens
import com.salahlock.app.verification.SwipeVerificationStage
import com.salahlock.app.verification.SwipeVerificationState

private data class StageCopy(val title: String, val explanation: String)

private val stageCopy = listOf(
    StageCopy("Remember", "Bring to mind the Salah you are confirming."),
    StageCopy("Recognise", "Acknowledge honestly that you have performed this prayer."),
    StageCopy("Reaffirm", "If you have prayed, reaffirm your commitment to consistency."),
)

internal object FocusedVerificationColors {
    val Background = Color(0xFF090E0C)
    val SecondaryBackground = Color(0xFF101B15)
    val CardSurface = Color(0xFF17251D)
    val Track = Color(0xFF1B2B23)
    val Primary = Color(0xFF138A60)
    val Accent = Color(0xFF26C58D)
    val Glow = Color(0xFF54DDAA)
    val PrimaryText = Color(0xFFF2F6F3)
    val SecondaryText = Color(0xFFAAB8B0)
    val InactiveProgress = Color(0xFF26332D)
}

@Composable
internal fun reducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

@Composable
fun SwipeVerificationScreen(
    state: SwipeVerificationState,
    onSwipeAccepted: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val reducedMotion = reducedMotionEnabled()
    val currentStep = (state.completedSwipes + 1).coerceIn(1, SwipeVerificationState.REQUIRED_SWIPES)
    val copy = stageCopy[currentStep - 1]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FocusedVerificationColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack, enabled = !state.isSubmitting) {
                Text("Back", color = FocusedVerificationColors.SecondaryText)
            }
            Text(
                "Step $currentStep of 3",
                style = MaterialTheme.typography.labelLarge,
                color = FocusedVerificationColors.SecondaryText,
                modifier = Modifier.testTag("swipe_step_text"),
            )
        }

        Spacer(Modifier.height(20.dp))
        Surface(
            shape = CircleShape,
            color = FocusedVerificationColors.CardSurface,
        ) {
            Icon(
                Icons.Rounded.Shield,
                contentDescription = "Focused accountability",
                tint = FocusedVerificationColors.Accent,
                modifier = Modifier.padding(14.dp).size(26.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Have you prayed ${state.prayer.displayName}?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = FocusedVerificationColors.PrimaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Take a moment before confirming.",
            style = MaterialTheme.typography.bodyMedium,
            color = FocusedVerificationColors.SecondaryText,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(28.dp))
        VerificationSegments(
            completed = state.completedSwipes,
            currentStep = currentStep,
            reducedMotion = reducedMotion,
        )

        Spacer(Modifier.height(36.dp))
        AnimatedContent(
            targetState = copy,
            transitionSpec = {
                if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(220)) togetherWith fadeOut(tween(140))
            },
            label = "swipe_stage_copy",
        ) { stage ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.semantics {
                    contentDescription = "${stage.title}. ${stage.explanation}"
                },
            ) {
                Text(
                    stage.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = FocusedVerificationColors.PrimaryText,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    stage.explanation,
                    style = MaterialTheme.typography.bodyLarge,
                    color = FocusedVerificationColors.SecondaryText,
                    textAlign = TextAlign.Center,
                    lineHeight = 26.sp,
                )
            }
        }
        Spacer(Modifier.height(44.dp))

        if (state.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        state.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Try again") }
                }
            }
        }

        SwipeTrack(
            completedSwipes = state.completedSwipes,
            enabled = !state.isSubmitting && state.errorMessage == null &&
                state.stage !in setOf(SwipeVerificationStage.COMPLETED, SwipeVerificationStage.CANCELLED),
            isSubmitting = state.isSubmitting,
            reducedMotion = reducedMotion,
            onAccepted = onSwipeAccepted,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (state.isSubmitting) "Recording Salah…" else "Swipe right to continue",
            style = MaterialTheme.typography.bodySmall,
            color = FocusedVerificationColors.SecondaryText,
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun VerificationSegments(
    completed: Int,
    currentStep: Int,
    reducedMotion: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(completed.coerceIn(0, 3).toFloat(), 0f..3f, 3)
                stateDescription = "$completed of 3 swipes completed"
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(3) { index ->
            val filled = index < completed
            val color by animateColorAsState(
                if (filled) FocusedVerificationColors.Glow else FocusedVerificationColors.InactiveProgress,
                if (reducedMotion) snap() else tween(220),
                label = "verification_segment_$index",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (!filled && index == currentStep - 1) 1.dp else 0.dp,
                        color = FocusedVerificationColors.Accent,
                        shape = CircleShape,
                    )
                    .background(color)
                    .testTag("swipe_segment_$index"),
            )
        }
    }
}

@Composable
private fun SwipeTrack(
    completedSwipes: Int,
    enabled: Boolean,
    isSubmitting: Boolean,
    reducedMotion: Boolean,
    onAccepted: () -> Unit,
) {
    val density = LocalDensity.current
    val handleSize = 64.dp
    val edgePadding = 4.dp
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var accepting by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(completedSwipes) {
        accepting = false
        dragOffset = 0f
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp),
    ) {
        val handlePx = with(density) { handleSize.toPx() }
        val edgePx = with(density) { edgePadding.toPx() }
        val maxTravel = (constraints.maxWidth - handlePx - edgePx * 2f).coerceAtLeast(1f)
        val threshold = maxTravel * 0.78f
        val trackProgress = (dragOffset / maxTravel).coerceIn(0f, 1f)
        val thresholdReached = dragOffset >= threshold
        val glowStrength by animateFloatAsState(
            targetValue = when {
                thresholdReached -> 1f
                isDragging -> 0.72f
                else -> 0.24f
            },
            animationSpec = if (reducedMotion) snap() else tween(200),
            label = "verification_glow_strength",
        )
        val handleElevation by animateDpAsState(
            targetValue = when {
                thresholdReached -> 18.dp
                isDragging -> 12.dp
                else -> 5.dp
            },
            animationSpec = if (reducedMotion) snap() else tween(140),
            label = "verification_handle_elevation",
        )
        val illuminatedTrack by animateColorAsState(
            targetValue = if (thresholdReached) FocusedVerificationColors.Glow.copy(alpha = 0.42f)
            else FocusedVerificationColors.Accent.copy(alpha = 0.16f + trackProgress * 0.18f),
            animationSpec = if (reducedMotion) snap() else tween(200),
            label = "verification_track_illumination",
        )
        val dragState = rememberDraggableState { delta ->
            dragOffset = (dragOffset + delta).coerceIn(0f, maxTravel)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("swipe_verification_control")
                .background(FocusedVerificationColors.Track, RoundedCornerShape(36.dp))
                .border(1.dp, FocusedVerificationColors.InactiveProgress, RoundedCornerShape(36.dp))
                .semantics(mergeDescendants = true) {
                    contentDescription = "Swipe right to complete verification step ${(completedSwipes + 1).coerceAtMost(3)} of 3"
                    stateDescription = when {
                        thresholdReached -> "Threshold reached. Release to accept."
                        isDragging -> "Swipe in progress. $completedSwipes of 3 completed."
                        else -> "$completedSwipes of 3 swipes completed"
                    }
                    customActions = listOf(
                        CustomAccessibilityAction("Complete current verification step") {
                            if (enabled && !accepting) {
                                accepting = true
                                onAccepted()
                                true
                            } else false
                        }
                    )
                },
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(trackProgress)
                    .clip(RoundedCornerShape(36.dp))
                    .background(illuminatedTrack),
            )

            if (enabled) {
                Text(
                    "SWIPE",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.8.sp,
                    color = FocusedVerificationColors.SecondaryText,
                )
            } else if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(24.dp),
                    color = FocusedVerificationColors.Accent,
                    strokeWidth = 2.dp,
                )
            }

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = edgePx + dragOffset
                        translationY = edgePx
                    }
                    .shadow(
                        elevation = handleElevation,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = FocusedVerificationColors.Glow.copy(alpha = glowStrength),
                        spotColor = FocusedVerificationColors.Glow.copy(alpha = glowStrength),
                    )
                    .size(handleSize)
                    .clip(CircleShape)
                    .background(
                        if (enabled) FocusedVerificationColors.Primary
                        else FocusedVerificationColors.Primary.copy(alpha = 0.45f)
                    )
                    .border(
                        1.dp,
                        FocusedVerificationColors.Glow.copy(alpha = 0.35f + glowStrength * 0.45f),
                        CircleShape,
                    )
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        enabled = enabled,
                        onDragStarted = { isDragging = true },
                        onDragStopped = {
                            val accepted = !accepting && dragOffset >= threshold
                            if (accepted) {
                                accepting = true
                                onAccepted()
                            }
                            isDragging = false
                            animate(
                                initialValue = dragOffset,
                                targetValue = 0f,
                                animationSpec = if (reducedMotion) snap() else tween(if (accepted) 180 else 220),
                            ) { value, _ -> dragOffset = value }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
