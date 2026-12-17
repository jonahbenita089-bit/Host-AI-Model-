package com.example.hostaimodel.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AnimatedSplashOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            textAlpha.animateTo(1f, animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(350)) + scaleOut(targetScale = 1.06f, animationSpec = tween(350))
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF312E81))
                    )
                )
                .testTag("animated_splash_screen"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp)
            ) {
                BrainLogo(
                    size = 132.dp,
                    animated = true,
                    variant = BrainLogoVariant.FULL,
                    pulseSpeed = BrainPulseSpeed.SLOW,
                    glowEnabled = true,
                    contentDescription = "Host AI Model Splash Logo"
                )
                Spacer(modifier = Modifier.height(24.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
                ) {
                    Text(
                        text = "Host AI Model",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Cloud AI Hosting",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFC4B5FD)
                    )
                }
            }
        }
    }
}

private data class WelcomeSlide(
    val title: String,
    val description: String,
    val pulseSpeed: BrainPulseSpeed
)

@Composable
fun WelcomeOnboardingDialog(
    onDismiss: () -> Unit
) {
    val slides = remember {
        listOf(
            WelcomeSlide(
                title = "Welcome to Host AI Model",
                description = "Browse Hugging Face, ModelScope, Ollama, and 9 more hubs to store models in your 2,000 GB cloud workspace.",
                pulseSpeed = BrainPulseSpeed.SLOW
            ),
            WelcomeSlide(
                title = "Build & Customize with AI",
                description = "Add up to 100 custom skills, customize live web apps through Gemini AI chat, and deploy instant API endpoints.",
                pulseSpeed = BrainPulseSpeed.FAST
            ),
            WelcomeSlide(
                title = "Share with the Community",
                description = "Publish hosted web apps to the live Community Feed so others can try, favorite, and clone your creations.",
                pulseSpeed = BrainPulseSpeed.NORMAL
            )
        )
    }

    var page by remember { mutableIntStateOf(0) }
    val current = slides[page]

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrainLogo(
                    size = 84.dp,
                    animated = true,
                    variant = BrainLogoVariant.FULL,
                    pulseSpeed = current.pulseSpeed,
                    contentDescription = current.title
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = current.title,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = current.description,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    slides.indices.forEach { idx ->
                        Surface(
                            modifier = Modifier.size(width = if (idx == page) 20.dp else 8.dp, height = 8.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = if (idx == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (page < slides.lastIndex) page++ else onDismiss()
                }
            ) {
                Text(if (page < slides.lastIndex) "Next" else "Get Started")
            }
        },
        dismissButton = {
            if (page < slides.lastIndex) {
                TextButton(onClick = onDismiss) { Text("Skip") }
            }
        }
    )
}
