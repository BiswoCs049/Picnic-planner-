package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AdminSession
import com.example.data.remote.AdminAuthRepository
import com.example.data.remote.PicnicRepository
import com.example.ui.PicnicWorkspaceScaffold
import com.example.ui.auth.AdminAuthGateScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromFirebase
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PicnicPlannerTheme
import com.example.ui.viewmodel.PicnicViewModel
import com.example.util.InviteLinkHelper
import com.example.util.PendingInvitePayload
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val UI_PREFS_NAME = "picnic_ui_prefs"
private const val KEY_DARK_THEME = "dark_theme_enabled"
private const val KEY_APP_THEME = "selected_app_theme"
private const val KEY_PETAL_RAIN = "petal_rain_enabled"

class MainActivity : ComponentActivity() {
    private val pendingInviteState = mutableStateOf<PendingInvitePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingInviteState.value = InviteLinkHelper.parseDeepLinkIntent(intent)
        val prefs = getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
        setContent {
            var isDarkTheme by remember { mutableStateOf(prefs.getBoolean(KEY_DARK_THEME, true)) }
            var selectedTheme by remember {
                mutableStateOf(AppTheme.fromId(prefs.getString(KEY_APP_THEME, AppTheme.LAVENDER.id)))
            }
            var isPetalRainEnabled by remember { mutableStateOf(prefs.getBoolean(KEY_PETAL_RAIN, true)) }
            val pendingInvite by pendingInviteState

            PicnicPlannerTheme(darkTheme = isDarkTheme, appTheme = selectedTheme) {
                AppContent(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { enabled ->
                        isDarkTheme = enabled
                        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
                    },
                    selectedTheme = selectedTheme,
                    onSelectTheme = { theme ->
                        selectedTheme = theme
                        prefs.edit().putString(KEY_APP_THEME, theme.id).apply()
                    },
                    isPetalRainEnabled = isPetalRainEnabled,
                    onTogglePetalRain = { enabled ->
                        isPetalRainEnabled = enabled
                        prefs.edit().putBoolean(KEY_PETAL_RAIN, enabled).apply()
                    },
                    pendingInvite = pendingInvite,
                    onConsumeInvite = { pendingInviteState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        InviteLinkHelper.parseDeepLinkIntent(intent)?.let { parsed ->
            pendingInviteState.value = parsed
        }
    }
}

@Composable
fun AppContent(
    isDarkTheme: Boolean = true,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    selectedTheme: AppTheme = AppTheme.LAVENDER,
    onSelectTheme: (AppTheme) -> Unit = {},
    isPetalRainEnabled: Boolean = true,
    onTogglePetalRain: (Boolean) -> Unit = {},
    pendingInvite: PendingInvitePayload? = null,
    onConsumeInvite: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var unlockedAdmin by remember(currentUser?.uid) { mutableStateOf<AdminSession?>(null) }
    var revokedReason by remember(currentUser?.uid) { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser == null) {
                unlockedAdmin = null
                revokedReason = null
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            isDarkTheme = isDarkTheme,
            selectedTheme = selectedTheme,
            onSelectTheme = onSelectTheme,
            isPetalRainEnabled = isPetalRainEnabled,
            pendingInvite = pendingInvite
        )
    } else {
        val uid = user.uid
        key(uid) {
            val adminAuthRepo = remember(uid) { AdminAuthRepository(context.applicationContext) }
            val activeAdmin = unlockedAdmin
            if (activeAdmin == null) {
                AdminAuthGateScreen(
                    adminAuthRepo = adminAuthRepo,
                    userEmail = user.email ?: uid,
                    onAdminUnlocked = { session ->
                        revokedReason = null
                        unlockedAdmin = session
                    },
                    onSignOutGoogle = {
                        signOutFromFirebase(
                            credentialManager = credentialManager,
                            scope = scope,
                            context = context,
                            onSignOutComplete = {
                                unlockedAdmin = null
                                revokedReason = null
                                currentUser = null
                            }
                        )
                    },
                    isDarkTheme = isDarkTheme,
                    selectedTheme = selectedTheme,
                    onSelectTheme = onSelectTheme,
                    isPetalRainEnabled = isPetalRainEnabled,
                    initialBannerMessage = revokedReason,
                    pendingInvite = pendingInvite,
                    onConsumeInvite = onConsumeInvite
                )
            } else {
                key("${uid}_${activeAdmin.uid}_${activeAdmin.sessionVersion}") {
                    val vmKey = "${uid}_${activeAdmin.uid}_${activeAdmin.sessionVersion}"
                    val picnicViewModel: PicnicViewModel = viewModel(
                        key = vmKey,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                PicnicViewModel(
                                    db = db,
                                    picnicRepo = PicnicRepository(db),
                                    adminAuthRepo = AdminAuthRepository(context.applicationContext),
                                    currentAdmin = activeAdmin
                                )
                            }
                        }
                    )
                    PicnicWorkspaceScaffold(
                        viewModel = picnicViewModel,
                        onSignOut = {
                            signOutFromFirebase(
                                credentialManager = credentialManager,
                                scope = scope,
                                context = context,
                                beforeFirebaseSignOut = { picnicViewModel.logSignOut() },
                                onSignOutComplete = {
                                    unlockedAdmin = null
                                    revokedReason = null
                                    currentUser = null
                                }
                            )
                        },
                        onSessionRevoked = { reason ->
                            AdminAuthRepository.clearLocalDeviceUnlock(context, uid)
                            revokedReason = reason
                            unlockedAdmin = null
                        },
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = onToggleDarkTheme,
                        selectedTheme = selectedTheme,
                        onSelectTheme = onSelectTheme,
                        isPetalRainEnabled = isPetalRainEnabled,
                        onTogglePetalRain = onTogglePetalRain
                    )
                }
            }
        }
    }
}
