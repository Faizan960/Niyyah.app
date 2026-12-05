package com.salahlock.app.ui.verification

import android.provider.Settings
import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalView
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
            text = if (state.isSubmitting) "Recording Salah…" else "Slide right to continue",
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
    val view = LocalView.current
    val handleWidth = 76.dp
    val handleHeight = 52.dp
    val edgePadding = 5.dp
    val trackShape = CircleShape
    val handleShape = RoundedCornerShape(26.dp)
    val colors = MaterialTheme.colorScheme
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
            .height(64.dp),
    ) {
        val handlePx = with(density) { handleWidth.toPx() }
        val edgePx = with(density) { edgePadding.toPx() }
        val maxTravel = (constraints.maxWidth - handlePx - edgePx * 2f).coerceAtLeast(1f)
        val threshold = maxTravel * 0.82f
        val trackProgress = (dragOffset / maxTravel).coerceIn(0f, 1f)
        val thresholdReached = dragOffset >= threshold
        val displayedProgress by animateFloatAsState(
            targetValue = if (thresholdReached) 1f else trackProgress,
            animationSpec = when {
                reducedMotion || !thresholdReached -> snap()
                else -> tween(
                    durationMillis = MotionTokens.SliderThreshold,
                    easing = MotionTokens.EmphasisEasing,
                )
            },
            label = "verification_track_progress",
        )
        val handleElevation by animateDpAsState(
            targetValue = when {
                thresholdReached -> 8.dp
                isDragging -> 6.dp
                else -> 2.dp
            },
            animationSpec = if (reducedMotion) snap() else tween(MotionTokens.SliderThreshold),
            label = "verification_handle_elevation",
        )
        val dragState = rememberDraggableState { delta ->
            dragOffset = (dragOffset + delta).coerceIn(0f, maxTravel)
        }

        fun acceptFromAlternative(): Boolean {
            if (!enabled || accepting) return false
            accepting = true
            onAccepted()
            return true
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("swipe_verification_control")
                .background(colors.surface, trackShape)
                .border(1.dp, colors.secondary, trackShape)
                .then(
                    if (reducedMotion) {
                        Modifier.clickable(enabled = enabled) { acceptFromAlternative() }
                    } else {
                        Modifier
                    }
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = "Slide to verify Salah, step ${(completedSwipes + 1).coerceAtMost(3)} of 3"
                    stateDescription = when {
                        thresholdReached -> "Threshold reached. Release to accept."
                        isDragging -> "Verification slide in progress. $completedSwipes of 3 completed."
                        else -> "$completedSwipes of 3 verification slides completed"
                    }
                    customActions = listOf(
                        CustomAccessibilityAction("Complete current verification step") {
                            acceptFromAlternative()
                        }
                    )
                },
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(displayedProgress)
                    .clip(trackShape)
                    .background(colors.secondaryContainer),
            )

            if (enabled) {
                Text(
                    text = when {
                        thresholdReached -> "Release to verify"
                        trackProgress >= 0.65f -> "Keep sliding"
                        trackProgress >= 0.42f -> "Verify"
                        else -> "Slide to verify Salah"
                    },
                    modifier = Modifier
                        .align(
                            when {
                                thresholdReached -> Alignment.CenterStart
                                trackProgress >= 0.65f -> Alignment.CenterStart
                                trackProgress >= 0.42f -> Alignment.CenterEnd
                                else -> Alignment.Center
                            }
                        )
                        .padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = if (thresholdReached) colors.onSecondaryContainer else colors.onSurfaceVariant,
                )
            } else if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(24.dp),
                    color = colors.secondary,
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
                        shape = handleShape,
                        clip = false,
                        ambientColor = colors.secondary.copy(alpha = 0.18f),
                        spotColor = colors.secondary.copy(alpha = 0.24f),
                    )
                    .width(handleWidth)
                    .height(handleHeight)
                    .clip(handleShape)
                    .background(
                        if (enabled) colors.secondary
                        else colors.secondary.copy(alpha = 0.45f)
                    )
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        enabled = enabled,
                        onDragStarted = {
                            isDragging = true
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        },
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
                                animationSpec = if (reducedMotion) snap() else MotionTokens.sliderReturnSpring(),
                            ) { value, _ -> dragOffset = value }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.onSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
