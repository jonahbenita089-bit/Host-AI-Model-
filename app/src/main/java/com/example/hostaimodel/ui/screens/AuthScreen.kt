package com.example.hostaimodel.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private suspend fun signInWithGoogleCredential(credential: Credential) {
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
        Firebase.auth.signInWithCredential(firebaseCredential).await()
    } else {
        throw IllegalStateException("Unexpected credential type: ${credential.type}")
    }
}

@Composable
fun AuthScreen(onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser != null) {
            onSignedIn()
            return@LaunchedEffect
        }
        val activity = context.findActivity() ?: return@LaunchedEffect
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank()) return@LaunchedEffect

        try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(result.credential)
            onSignedIn()
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
        } catch (_: GetCredentialCancellationException) {
        } catch (e: Exception) {
            Log.d("AuthScreen", "Auto sign-in skipped: ${e.message}")
        }
    }

    val handleGoogleSignIn: () -> Unit = {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val activity = context.findActivity() ?: throw IllegalStateException("Activity not found")
                val credentialManager = CredentialManager.create(activity)
                val webClientId = context.getString(R.string.default_web_client_id)

                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()

                val result = credentialManager.getCredential(activity, request)
                signInWithGoogleCredential(result.credential)
                onSignedIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                Log.w("AuthScreen", "Sign-in cancelled", e)
                errorMessage = "Sign-in was cancelled."
            } catch (e: NoCredentialException) {
                Log.w("AuthScreen", "No Google account available", e)
                errorMessage = "No Google account available on this device. Please add a Google account in device Settings."
            } catch (e: Exception) {
                Log.e("AuthScreen", "Sign-in failed", e)
                errorMessage = e.localizedMessage ?: "Sign-in failed. Please try again."
            } finally {
                isLoading = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1E3A8A), Color(0xFF7C3AED))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BrainLogo(
                    size = 88.dp,
                    animated = true,
                    variant = BrainLogoVariant.FULL,
                    pulseSpeed = BrainPulseSpeed.SLOW,
                    contentDescription = "Host AI Model logo"
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Host AI Model",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Browse, download, and host AI models in 2,000 GB cloud storage with instant web apps and API access.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(28.dp))

                if (isLoading) {
                    BrainLoader(
                        text = "Signing in with Google...",
                        size = 52.dp,
                        pulseSpeed = BrainPulseSpeed.NORMAL,
                        modifier = Modifier.testTag("auth_loading")
                    )
                } else {
                    Button(
                        onClick = handleGoogleSignIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Sign in with Google", fontSize = 16.sp)
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
