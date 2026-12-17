package com.example.hostaimodel.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

enum class BrainLogoVariant {
    FULL,
    ICON,
    MONOCHROME
}

enum class BrainPulseSpeed(
    val minScale: Float,
    val maxScale: Float,
    val cycleMillis: Int,
    val baseGlowAlpha: Float,
    val twinkleIntensity: Float
) {
    SUBTLE(minScale = 0.98f, maxScale = 1.02f, cycleMillis = 2000, baseGlowAlpha = 0f, twinkleIntensity = 0.15f),
    SLOW(minScale = 0.95f, maxScale = 1.05f, cycleMillis = 1500, baseGlowAlpha = 0.24f, twinkleIntensity = 0.45f),
    NORMAL(minScale = 0.92f, maxScale = 1.08f, cycleMillis = 1150, baseGlowAlpha = 0.38f, twinkleIntensity = 0.70f),
    FAST(minScale = 0.90f, maxScale = 1.10f, cycleMillis = 800, baseGlowAlpha = 0.56f, twinkleIntensity = 1.0f)
}

private fun Context.areSystemAnimationsEnabled(): Boolean {
    return try {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f) > 0f
    } catch (_: Exception) {
        true
    }
}

@Composable
fun BrainLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    animated: Boolean = true,
    variant: BrainLogoVariant = BrainLogoVariant.ICON,
    tint: Color? = null,
    glowEnabled: Boolean = true,
    pulseSpeed: BrainPulseSpeed = BrainPulseSpeed.NORMAL,
    popTrigger: Int = 0,
    onAnimationEnd: (() -> Unit)? = null,
    contentDescription: String? = "Host AI Model logo"
) {
    val context = LocalContext.current
    val animationsAllowed = remember(context) { context.areSystemAnimationsEnabled() }
    val shouldAnimate = animated && animationsAllowed
    val darkMode = isSystemInDarkTheme()

    val startColor = if (darkMode) Color(0xFF818CF8) else Color(0xFF6366F1)
    val endColor = if (darkMode) Color(0xFFA78BFA) else Color(0xFF8B5CF6)
    val resolvedMonoColor = tint ?: LocalContentColor.current

    // Invoke task-bound callback cleanly when animation turns off
    val wasAnimating = remember { androidx.compose.runtime.mutableStateOf(shouldAnimate) }
    DisposableEffect(shouldAnimate) {
        if (wasAnimating.value && !shouldAnimate) {
            onAnimationEnd?.invoke()
        }
        wasAnimating.value = shouldAnimate
        onDispose { }
    }

    // One-shot celebratory pop (1.0 -> 1.15 -> 1.0 in 400ms)
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(popTrigger) {
        if (popTrigger > 0 && animationsAllowed) {
            popScale.snapTo(1f)
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = keyframes {
                    durationMillis = 400
                    1.15f at 160 using FastOutSlowInEasing
                    1.0f at 400 using FastOutSlowInEasing
                }
            )
            onAnimationEnd?.invoke()
        }
    }

    val breatheScale: Float
    val twinklePhase: Float
    if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "brain_breathing")
        breatheScale = transition.animateFloat(
            initialValue = pulseSpeed.minScale,
            targetValue = pulseSpeed.maxScale,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = pulseSpeed.cycleMillis
                    pulseSpeed.minScale at 0 using FastOutSlowInEasing
                    pulseSpeed.maxScale at (pulseSpeed.cycleMillis * 0.45f).toInt() using FastOutSlowInEasing
                    pulseSpeed.minScale at (pulseSpeed.cycleMillis * 0.90f).toInt() using FastOutSlowInEasing
                    pulseSpeed.minScale at pulseSpeed.cycleMillis
                },
                repeatMode = RepeatMode.Restart
            ),
            label = "brain_scale"
        ).value

        twinklePhase = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = pulseSpeed.cycleMillis * 2, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "neural_twinkle"
        ).value
    } else {
        breatheScale = 1f
        twinklePhase = 0.25f
    }

    val finalScale = breatheScale * popScale.value
    val scaleFraction = ((breatheScale - pulseSpeed.minScale) /
        (pulseSpeed.maxScale - pulseSpeed.minScale).coerceAtLeast(0.01f)).coerceIn(0f, 1f)

    val a11yModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(a11yModifier)
            .graphicsLayer {
                scaleX = finalScale
                scaleY = finalScale
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            fun sx(x: Float) = x / 108f * w
            fun sy(y: Float) = y / 108f * h
            val strokeScale = w / 108f

            val strokeBrush = if (variant == BrainLogoVariant.MONOCHROME) {
                Brush.linearGradient(listOf(resolvedMonoColor, resolvedMonoColor))
            } else {
                Brush.linearGradient(
                    colors = listOf(startColor, endColor),
                    start = Offset(sx(18f), sy(20f)),
                    end = Offset(sx(90f), sy(86f))
                )
            }

            val glowColor = if (variant == BrainLogoVariant.MONOCHROME) resolvedMonoColor else endColor
            val effectiveGlow = if (glowEnabled && pulseSpeed.baseGlowAlpha > 0f) {
                (pulseSpeed.baseGlowAlpha * (0.65f + 0.55f * scaleFraction)).coerceIn(0f, 0.85f)
            } else 0f

            if (effectiveGlow > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = effectiveGlow * 0.55f),
                            startColor.copy(alpha = effectiveGlow * 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(w / 2f, h / 2f),
                        radius = w * 0.54f
                    ),
                    radius = w * 0.54f,
                    center = Offset(w / 2f, h / 2f)
                )
            }

            // Left Hemisphere
            val leftBrain = Path().apply {
                moveTo(sx(51f), sy(22f))
                cubicTo(sx(39f), sy(22f), sx(30f), sy(29f), sx(27f), sy(39f))
                cubicTo(sx(21f), sy(42f), sx(18f), sy(48f), sx(19f), sy(55f))
                cubicTo(sx(17f), sy(62f), sx(21f), sy(70f), sx(28f), sy(74f))
                cubicTo(sx(31f), sy(80f), sx(39f), sy(84f), sx(47f), sy(83f))
                cubicTo(sx(50f), sy(83f), sx(51f), sy(81f), sx(51f), sy(78f))
                close()
            }
            // Right Hemisphere
            val rightBrain = Path().apply {
                moveTo(sx(57f), sy(22f))
                cubicTo(sx(69f), sy(22f), sx(78f), sy(29f), sx(81f), sy(39f))
                cubicTo(sx(87f), sy(42f), sx(90f), sy(48f), sx(89f), sy(55f))
                cubicTo(sx(91f), sy(62f), sx(87f), sy(70f), sx(80f), sy(74f))
                cubicTo(sx(77f), sy(80f), sx(69f), sy(84f), sx(61f), sy(83f))
                cubicTo(sx(58f), sy(83f), sx(57f), sy(81f), sx(57f), sy(78f))
                close()
            }

            val outerStroke = Stroke(
                width = (4.2f * strokeScale).coerceAtLeast(1.8f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            drawPath(leftBrain, brush = strokeBrush, style = outerStroke)
            drawPath(rightBrain, brush = strokeBrush, style = outerStroke)

            // Geometric gyri / neural circuit folds
            val circuits = Path().apply {
                // Left folds
                moveTo(sx(34f), sy(38f))
                quadraticTo(sx(41f), sy(37f), sx(45f), sy(44f))
                moveTo(sx(27f), sy(52f))
                quadraticTo(sx(36f), sy(50f), sx(42f), sy(56f))
                moveTo(sx(32f), sy(67f))
                quadraticTo(sx(40f), sy(65f), sx(45f), sy(70f))
                // Right folds
                moveTo(sx(74f), sy(38f))
                quadraticTo(sx(67f), sy(37f), sx(63f), sy(44f))
                moveTo(sx(81f), sy(52f))
                quadraticTo(sx(72f), sy(50f), sx(66f), sy(56f))
                moveTo(sx(76f), sy(67f))
                quadraticTo(sx(68f), sy(65f), sx(63f), sy(70f))
            }
            val innerStroke = Stroke(
                width = (2.8f * strokeScale).coerceAtLeast(1.2f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            drawPath(circuits, brush = strokeBrush, style = innerStroke)

            // Cross-hemisphere synapse bridge
            drawLine(
                brush = strokeBrush,
                start = Offset(sx(45f), sy(44f)),
                end = Offset(sx(63f), sy(44f)),
                strokeWidth = (1.9f * strokeScale).coerceAtLeast(1f),
                cap = StrokeCap.Round,
                alpha = 0.55f
            )
            drawLine(
                brush = strokeBrush,
                start = Offset(sx(42f), sy(56f)),
                end = Offset(sx(66f), sy(56f)),
                strokeWidth = (1.9f * strokeScale).coerceAtLeast(1f),
                cap = StrokeCap.Round,
                alpha = 0.55f
            )

            // Subtle cloud hosting cradle motif for FULL variant
            if (variant == BrainLogoVariant.FULL) {
                val cloudArc = Path().apply {
                    moveTo(sx(31f), sy(93f))
                    lineTo(sx(77f), sy(93f))
                    cubicTo(sx(83f), sy(93f), sx(86f), sy(89f), sx(85f), sy(85f))
                    cubicTo(sx(84f), sy(81f), sx(80f), sy(80f), sx(76f), sy(81f))
                    moveTo(sx(31f), sy(93f))
                    cubicTo(sx(25f), sy(93f), sx(22f), sy(89f), sx(23f), sy(85f))
                    cubicTo(sx(24f), sy(81f), sx(28f), sy(80f), sx(32f), sy(81f))
                }
                drawPath(
                    cloudArc,
                    brush = strokeBrush,
                    style = Stroke(width = (2.9f * strokeScale).coerceAtLeast(1.3f), cap = StrokeCap.Round),
                    alpha = 0.9f
                )
            }

            // Staggered neural nodes
            val nodes = listOf(
                Offset(sx(45f), sy(44f)) to 0.0f,
                Offset(sx(63f), sy(44f)) to 0.17f,
                Offset(sx(42f), sy(56f)) to 0.34f,
                Offset(sx(66f), sy(56f)) to 0.51f,
                Offset(sx(45f), sy(70f)) to 0.68f,
                Offset(sx(63f), sy(70f)) to 0.85f
            )
            val nodeBaseColor = when (variant) {
                BrainLogoVariant.MONOCHROME -> resolvedMonoColor
                else -> if (darkMode) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
            }
            val dotRadius = (3.2f * strokeScale).coerceAtLeast(1.5f)
            nodes.forEach { (center, phaseOffset) ->
                val wave = if (shouldAnimate) {
                    val angle = (twinklePhase + phaseOffset) * 2.0 * PI
                    ((sin(angle).toFloat() + 1f) * 0.5f)
                } else 0.7f
                val nodeAlpha = (0.35f + 0.65f * wave * pulseSpeed.twinkleIntensity).coerceIn(0.35f, 1f)
                val radiusScale = 0.85f + 0.35f * wave
                drawCircle(
                    color = nodeBaseColor.copy(alpha = nodeAlpha),
                    radius = dotRadius * radiusScale,
                    center = center
                )
            }
        }
    }
}

@Composable
fun BrainLoader(
    text: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    variant: BrainLogoVariant = BrainLogoVariant.ICON,
    pulseSpeed: BrainPulseSpeed = BrainPulseSpeed.NORMAL,
    horizontal: Boolean = false
) {
    if (horizontal) {
        androidx.compose.foundation.layout.Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BrainLogo(
                size = size,
                animated = true,
                variant = variant,
                pulseSpeed = pulseSpeed,
                contentDescription = text ?: "Loading"
            )
            if (!text.isNullOrBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BrainLogo(
                size = size,
                animated = true,
                variant = variant,
                pulseSpeed = pulseSpeed,
                contentDescription = text ?: "Loading"
            )
            if (!text.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun BrainLoadingOverlay(
    visible: Boolean,
    message: String,
    subtitle: String? = null,
    pulseSpeed: BrainPulseSpeed = BrainPulseSpeed.NORMAL
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .testTag("brain_loading_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .padding(32.dp)
                    .widthIn(min = 240.dp, max = 340.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    BrainLogo(
                        size = 76.dp,
                        animated = true,
                        variant = BrainLogoVariant.FULL,
                        pulseSpeed = pulseSpeed,
                        contentDescription = message
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BrainEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BrainLogo(
            size = 96.dp,
            animated = true,
            variant = BrainLogoVariant.FULL,
            pulseSpeed = BrainPulseSpeed.SLOW,
            contentDescription = title
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
            ) {
                Text(actionLabel)
            }
        }
    }
}
