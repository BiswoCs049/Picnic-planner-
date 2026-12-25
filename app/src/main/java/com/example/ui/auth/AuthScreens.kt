package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.AdminSession
import com.example.data.model.WorkspaceAuthStatus
import com.example.data.remote.AdminAuthRepository
import com.example.data.remote.GateAccessResult
import com.example.util.InviteMode
import com.example.util.PendingInvitePayload
import com.example.ui.components.CompactThemeChipRow
import com.example.ui.components.SakuraRainOverlay
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.LocalAppThemePalette
import com.example.ui.theme.SageSoft
import com.example.ui.theme.SakuraBlossom
import com.example.ui.theme.SakuraPetal
import com.example.ui.theme.SakuraSoftContainer
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutFromFirebase(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    context: Context? = null,
    beforeFirebaseSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            val currentUid = Firebase.auth.currentUser?.uid
            try {
                beforeFirebaseSignOut()
            } catch (e: Exception) {
                Log.w("Auth", "Pre-signout cleanup warning: ${e.message}")
            }
            if (context != null) {
                try {
                    AdminAuthRepository.clearLocalDeviceUnlock(context, currentUid)
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear device unlock state: ${e.message}")
                }
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    isDarkTheme: Boolean = true,
    selectedTheme: AppTheme = AppTheme.LAVENDER,
    onSelectTheme: (AppTheme) -> Unit = {},
    isPetalRainEnabled: Boolean = true,
    pendingInvite: PendingInvitePayload? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val themePalette = LocalAppThemePalette.current
    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope
        )
    }

    val backdropBrush = Brush.verticalGradient(
        colors = if (isDarkTheme) themePalette.darkBgGradient else themePalette.lightBgGradient
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(themePalette.glowPrimary.copy(alpha = if (isDarkTheme) 0.34f else 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.82f, size.height * 0.14f),
                        radius = size.width * 0.72f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(themePalette.glowSecondary.copy(alpha = if (isDarkTheme) 0.22f else 0.12f), Color.Transparent),
                        center = Offset(size.width * 0.16f, size.height * 0.84f),
                        radius = size.width * 0.60f
                    )
                )
            }
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        if (isPetalRainEnabled) {
            SakuraRainOverlay(alphaMultiplier = if (isDarkTheme) 0.95f else 0.72f)
        }
        Column(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CompactThemeChipRow(
                selectedTheme = selectedTheme,
                onSelectTheme = onSelectTheme
            )
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_picnic_hero),
                        contentDescription = stringResource(R.string.hero_banner_desc),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forest,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Multi-Admin Group Management",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Plan group outings, track participant contributions, monitor expenses, and sync real-time financial reports across administrators.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        if (pendingInvite != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().testTag("auth_invite_banner")
                            ) {
                                Text(
                                    text = buildString {
                                        append("Invited to ")
                                        append(pendingInvite.workspaceName.ifBlank { "Picnic Planner" })
                                        if (pendingInvite.username.isNotBlank()) {
                                            append(" as @${pendingInvite.username}")
                                        }
                                        append(" • Sign in with Google to continue.")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                errorMessage = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    }
                                )
                            },
                            enabled = !isSigningIn && !isCheckingAutoSignIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (isSigningIn || isCheckingAutoSignIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(if (isCheckingAutoSignIn) "Checking session..." else "Signing in...")
                            } else {
                                Icon(Icons.Rounded.Shield, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.sign_in_with_google),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Text(
                            text = "Sign in with Google to open the picnic workspace.",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuthGateScreen(
    adminAuthRepo: AdminAuthRepository,
    userEmail: String,
    onAdminUnlocked: (AdminSession) -> Unit,
    onSignOutGoogle: () -> Unit,
    isDarkTheme: Boolean = true,
    selectedTheme: AppTheme = AppTheme.LAVENDER,
    onSelectTheme: (AppTheme) -> Unit = {},
    isPetalRainEnabled: Boolean = true,
    initialBannerMessage: String? = null,
    pendingInvite: PendingInvitePayload? = null,
    onConsumeInvite: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val themePalette = LocalAppThemePalette.current
    var status by remember { mutableStateOf<WorkspaceAuthStatus?>(null) }
    var isLoadingStatus by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(initialBannerMessage) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var isUntrustedDevice by remember { mutableStateOf(false) }
    var canOfferTrustDevice by remember { mutableStateOf(false) }
    var trustThisDevice by remember { mutableStateOf(false) }

    // Shared / Login fields
    var username by remember(pendingInvite) { mutableStateOf(pendingInvite?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var sharedKey by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showSharedKey by remember { mutableStateOf(false) }

    // First-run Super Admin setup & Access Request fields
    var workspaceName by remember { mutableStateOf("Meadow Picnic Club") }
    var currencySymbol by remember { mutableStateOf("$") }
    var displayName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var requestMode by remember(pendingInvite) {
        mutableStateOf(pendingInvite?.mode == InviteMode.REQUEST_ACCESS)
    }
    var currencyExpanded by remember { mutableStateOf(false) }
    val currencies = listOf("$", "₹", "€", "£")

    // Mandatory temporary password change flow
    var forceChangeSession by remember { mutableStateOf<AdminSession?>(null) }
    var tempExpiresAtMillis by remember { mutableStateOf<Long?>(null) }
    var tempCurrentPass by remember { mutableStateOf("") }
    var tempNewPass by remember { mutableStateOf("") }
    var tempConfirmPass by remember { mutableStateOf("") }
    var showManualLogin by remember { mutableStateOf(false) }

    fun refreshStatus() {
        scope.launch {
            isLoadingStatus = true
            errorMsg = initialBannerMessage
            infoMsg = null
            adminAuthRepo.checkGateAccess()
                .onSuccess { gate ->
                    when (gate) {
                        is GateAccessResult.Unlocked -> {
                            isLoadingStatus = false
                            onConsumeInvite()
                            onAdminUnlocked(gate.session)
                        }
                        is GateAccessResult.MustChangePassword -> {
                            isLoadingStatus = false
                            forceChangeSession = gate.session
                            tempExpiresAtMillis = gate.expiresAtMillis
                            showManualLogin = true
                        }
                        is GateAccessResult.SignInRequired -> {
                            isUntrustedDevice = gate.isUntrustedDevice
                            canOfferTrustDevice = gate.canOfferTrustDevice
                            trustThisDevice = gate.canOfferTrustDevice
                            adminAuthRepo.checkWorkspaceStatus()
                                .onSuccess { ws ->
                                    status = ws
                                    isLoadingStatus = false
                                    showManualLogin = true
                                    infoMsg = gate.infoMessage
                                    val prefill = if (gate.isUntrustedDevice) {
                                        ""
                                    } else {
                                        gate.suggestedUsername.ifBlank {
                                            ws.activeAdminSession?.username.orEmpty()
                                        }
                                    }
                                    if (username.isBlank() && prefill.isNotBlank()) {
                                        username = prefill
                                    }
                                }
                                .onFailure { err ->
                                    isLoadingStatus = false
                                    errorMsg = err.localizedMessage ?: "Failed to check workspace status."
                                    showManualLogin = true
                                }
                        }
                    }
                }
                .onFailure { accessErr ->
                    adminAuthRepo.checkWorkspaceStatus()
                        .onSuccess { ws ->
                            status = ws
                            isLoadingStatus = false
                            errorMsg = accessErr.localizedMessage ?: "Unable to unlock workspace automatically."
                            showManualLogin = true
                            ws.activeAdminSession?.let { active ->
                                if (username.isBlank()) username = active.username
                            }
                        }
                        .onFailure { err ->
                            isLoadingStatus = false
                            errorMsg = err.localizedMessage ?: accessErr.localizedMessage ?: "Failed to check workspace status."
                            showManualLogin = true
                        }
                }
        }
    }

    LaunchedEffect(Unit) {
        refreshStatus()
    }

    val gateBackdrop = Brush.verticalGradient(
        colors = if (isDarkTheme) themePalette.darkBgGradient else themePalette.lightBgGradient
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(gateBackdrop)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(themePalette.glowPrimary.copy(alpha = if (isDarkTheme) 0.34f else 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.82f, size.height * 0.12f),
                        radius = size.width * 0.72f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(themePalette.glowSecondary.copy(alpha = if (isDarkTheme) 0.18f else 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.86f),
                        radius = size.width * 0.58f
                    )
                )
            }
            .systemBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isPetalRainEnabled) {
            SakuraRainOverlay(alphaMultiplier = if (isDarkTheme) 0.75f else 0.55f)
        }
        if (isLoadingStatus) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text("Checking workspace configuration...", style = MaterialTheme.typography.bodyMedium)
            }
        } else if (forceChangeSession != null) {
            val activeForceSession = forceChangeSession!!
            Card(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag("force_password_change_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Password Change Required",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "@${activeForceSession.effectiveUsername} signed in with a temporary password. Choose a permanent strong password (8+ chars, uppercase, lowercase, digit) before opening Picnic Planner.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (tempExpiresAtMillis != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Temporary password expires at ${java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.US).format(java.util.Date(tempExpiresAtMillis!!))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (errorMsg != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = tempCurrentPass,
                        onValueChange = { tempCurrentPass = it },
                        label = { Text("Temporary Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("force_current_temp_password")
                    )
                    OutlinedTextField(
                        value = tempNewPass,
                        onValueChange = { tempNewPass = it },
                        label = { Text("New Strong Password (8+ chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("force_new_password")
                    )
                    OutlinedTextField(
                        value = tempConfirmPass,
                        onValueChange = { tempConfirmPass = it },
                        label = { Text("Confirm New Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("force_confirm_password")
                    )
                    Button(
                        onClick = {
                            errorMsg = null
                            if (tempNewPass != tempConfirmPass) {
                                errorMsg = "Passwords do not match."
                                return@Button
                            }
                            isSubmitting = true
                            scope.launch {
                                val res = adminAuthRepo.completeForcedPasswordChange(
                                    currentAdmin = activeForceSession,
                                    currentTempPassword = tempCurrentPass,
                                    newPassword = tempNewPass
                                )
                                isSubmitting = false
                                res.onSuccess { updated ->
                                    forceChangeSession = null
                                    onConsumeInvite()
                                    onAdminUnlocked(updated)
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Failed to update password."
                                }
                            }
                        },
                        enabled = !isSubmitting && tempCurrentPass.isNotBlank() && tempNewPass.isNotBlank() && tempConfirmPass.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("force_password_submit"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(if (isSubmitting) "Updating..." else "Save Permanent Password & Continue")
                    }
                    OutlinedButton(
                        onClick = onSignOutGoogle,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Switch Account")
                    }
                }
            }
        } else {
            val wsStatus = status
            val isInitialized = wsStatus?.isWorkspaceInitialized == true

            Card(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isInitialized) {
                                    wsStatus.workspaceName
                                } else {
                                    "First-Time Super Admin Setup"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "Google: $userEmail",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (isInitialized) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!requestMode) {
                                Button(
                                    onClick = { requestMode = false; errorMsg = null },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("auth_mode_sign_in"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) { Text("Sign In") }
                                OutlinedButton(
                                    onClick = { requestMode = true; errorMsg = null },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("auth_mode_request_access"),
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Request Access") }
                            } else {
                                OutlinedButton(
                                    onClick = { requestMode = false; errorMsg = null },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("auth_mode_sign_in"),
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Sign In") }
                                Button(
                                    onClick = { requestMode = true; errorMsg = null },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("auth_mode_request_access"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) { Text("Request Access") }
                            }
                        }
                    }

                    Text(
                        text = when {
                            !isInitialized -> "No workspace exists yet. Create the Super Admin account and set the Shared Authentication Key that all admins will use."
                            requestMode -> "Submit an access request to Master Super Admin biswo.py. Once approved, sign in with your password and the shared key."
                            else -> "Enter your individual admin username, password, and the workspace shared authentication key to unlock management tools."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (pendingInvite != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().testTag("gate_invite_banner")
                        ) {
                            Text(
                                text = buildString {
                                    append("Invite link loaded")
                                    if (pendingInvite.workspaceName.isNotBlank()) {
                                        append(" for ${pendingInvite.workspaceName}")
                                    }
                                    if (pendingInvite.username.isNotBlank()) {
                                        append(" (@${pendingInvite.username})")
                                    }
                                    append(". Enter your password and Shared Key to unlock.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    CompactThemeChipRow(
                        selectedTheme = selectedTheme,
                        onSelectTheme = onSelectTheme
                    )

                    if (isUntrustedDevice && errorMsg == null) {
                        Surface(
                            color = HarvestAmberContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HarvestAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().testTag("untrusted_device_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = HarvestAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = infoMsg ?: "Untrusted device: Admin ID, Password, and Shared Key are required.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HarvestAmber
                                )
                            }
                        }
                    } else if (infoMsg != null && errorMsg == null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMsg ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (errorMsg != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (!isInitialized) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = workspaceName,
                                onValueChange = { workspaceName = it },
                                label = { Text("Workspace Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("setup_workspace_name")
                            )
                            ExposedDropdownMenuBox(
                                expanded = currencyExpanded,
                                onExpandedChange = { currencyExpanded = it },
                                modifier = Modifier.width(108.dp)
                            ) {
                                OutlinedTextField(
                                    value = currencySymbol,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Currency") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .testTag("setup_currency")
                                )
                                ExposedDropdownMenu(
                                    expanded = currencyExpanded,
                                    onDismissRequest = { currencyExpanded = false }
                                ) {
                                    currencies.forEach { sym ->
                                        DropdownMenuItem(
                                            text = { Text(sym) },
                                            onClick = {
                                                currencySymbol = sym
                                                currencyExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Super Admin Full Name") },
                            leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_display_name")
                        )
                    } else if (requestMode) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Full Name *") },
                            leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_full_name")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone Number (optional)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_phone_input")
                        )
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Admin Username") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_username_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = {
                            Text(
                                when {
                                    !isInitialized -> "Create Personal Password (6+ chars)"
                                    requestMode -> "Create Strong Password (8+ chars, A-z & 0-9)"
                                    else -> "Admin Password"
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_password_input")
                    )

                    OutlinedTextField(
                        value = sharedKey,
                        onValueChange = { sharedKey = it },
                        label = {
                            Text(if (isInitialized) "Shared Authentication Key" else "Set Shared Auth Key (6+ chars)")
                        },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showSharedKey = !showSharedKey }) {
                                Icon(
                                    imageVector = if (showSharedKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle shared key visibility"
                                )
                            }
                        },
                        visualTransformation = if (showSharedKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_shared_key_input")
                    )

                    if (isInitialized && !requestMode && canOfferTrustDevice) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("trust_this_device_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = trustThisDevice,
                                onCheckedChange = { trustThisDevice = it },
                                modifier = Modifier.testTag("trust_this_device_checkbox")
                            )
                            Text(
                                text = "Trust this device (open without password on this phone only)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = {
                            errorMsg = null
                            infoMsg = null
                            isSubmitting = true
                            scope.launch {
                                if (isInitialized && requestMode) {
                                    val reqRes = adminAuthRepo.requestAdminAccess(
                                        username = username,
                                        fullName = displayName,
                                        phone = phone,
                                        password = password,
                                        sharedAuthKey = sharedKey
                                    )
                                    isSubmitting = false
                                    reqRes.onSuccess { msg ->
                                        infoMsg = msg
                                        requestMode = false
                                        password = ""
                                    }.onFailure { err ->
                                        errorMsg = err.localizedMessage ?: "Access request failed."
                                    }
                                } else {
                                    val res = if (isInitialized) {
                                        adminAuthRepo.verifyAndUnlockAdmin(
                                            username = username,
                                            password = password,
                                            sharedAuthKey = sharedKey,
                                            trustThisDevice = trustThisDevice
                                        )
                                    } else {
                                        adminAuthRepo.bootstrapSuperAdmin(
                                            workspaceName = workspaceName,
                                            currencySymbol = currencySymbol,
                                            username = username,
                                            displayName = displayName,
                                            password = password,
                                            sharedAuthKey = sharedKey
                                        )
                                    }
                                    isSubmitting = false
                                    res.onSuccess { session ->
                                        if (session.mustChangePassword) {
                                            forceChangeSession = session
                                            tempCurrentPass = password
                                            password = ""
                                        } else {
                                            onConsumeInvite()
                                            onAdminUnlocked(session)
                                        }
                                    }.onFailure { err ->
                                        errorMsg = err.localizedMessage ?: "Verification failed."
                                    }
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_unlock_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verifying...")
                        } else {
                            Text(
                                text = when {
                                    !isInitialized -> "Initialize Workspace & Sign In"
                                    requestMode -> "Submit Access Request"
                                    else -> "Unlock Picnic Planner"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            modifier = Modifier.testTag("switch_google_account_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Switch Account")
                        }
                        if (errorMsg != null) {
                            TextButton(onClick = { refreshStatus() }) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}
