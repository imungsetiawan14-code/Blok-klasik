package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.SoundEffectsPlayer
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.LocalPreferencesDataSource
import com.example.data.ScoreRepository
import com.example.ui.GameViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GameScreen
import com.example.ui.screens.ScoreboardScreen
import com.example.ui.theme.BlokKlasikTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppRoute {
    GAME,
    SCOREBOARD
}

class MainActivity : ComponentActivity() {

    private lateinit var soundPlayer: SoundEffectsPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        soundPlayer = SoundEffectsPlayer(applicationContext)

        setContent {
            BlokKlasikTheme {
                AppContent(soundPlayer = soundPlayer)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::soundPlayer.isInitialized) {
            soundPlayer.release()
        }
    }
}

@Composable
private fun AppContent(soundPlayer: SoundEffectsPlayer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedBlokKlasikApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email ?: "Pemain",
                userEmail = user.email,
                soundPlayer = soundPlayer,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = Firebase.auth.currentUser }
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedBlokKlasikApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    soundPlayer: SoundEffectsPlayer,
    onSignOut: () -> Unit
) {
    val gameViewModel: GameViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = ScoreRepository(
                    db = db,
                    localPrefs = LocalPreferencesDataSource(app)
                )
                GameViewModel(
                    repository = repository,
                    soundPlayer = soundPlayer,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val gameState by gameViewModel.gameState.collectAsStateWithLifecycle()
    val scoreboardState by gameViewModel.scoreboardState.collectAsStateWithLifecycle()
    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.GAME) }

    AnimatedContent(
        targetState = currentRoute,
        transitionSpec = {
            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
        },
        label = "route_transition"
    ) { route ->
        when (route) {
            AppRoute.GAME -> {
                GameScreen(
                    state = gameState,
                    onToggleSound = gameViewModel::toggleSound,
                    onOpenScoreboard = { currentRoute = AppRoute.SCOREBOARD },
                    onRequestRestart = gameViewModel::requestRestart,
                    onConfirmRestart = gameViewModel::confirmRestart,
                    onDismissRestart = gameViewModel::dismissRestartDialog,
                    onPieceSelected = gameViewModel::onPieceSelected,
                    onDragStarted = gameViewModel::onDragStarted,
                    onDragHover = gameViewModel::onDragHover,
                    onDragEnded = gameViewModel::onDragEnded,
                    onBoardCellTapped = gameViewModel::onBoardCellTapped,
                    onPopupConsumed = gameViewModel::clearFloatingPopup
                )
            }
            AppRoute.SCOREBOARD -> {
                ScoreboardScreen(
                    state = scoreboardState,
                    userEmail = userEmail,
                    onNavigateBack = { currentRoute = AppRoute.GAME },
                    onClearHistory = gameViewModel::clearScoreboardHistory,
                    onSignOut = onSignOut
                )
            }
        }
    }
}
