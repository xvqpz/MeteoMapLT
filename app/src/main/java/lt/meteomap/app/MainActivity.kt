package lt.meteomap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import lt.meteomap.app.ui.AuthViewModel
import lt.meteomap.app.ui.MapScreen
import lt.meteomap.app.ui.MapViewModel
import lt.meteomap.app.ui.RegisterScreen
import lt.meteomap.app.ui.SignInScreen
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        enableEdgeToEdge()

        val app = application as MeteoMapApplication

        setContent {
            MaterialTheme {
                val authViewModel: AuthViewModel = viewModel(
                    factory = simpleFactory { AuthViewModel(app.authRepository) },
                )
                val mapViewModel: MapViewModel = viewModel(
                    factory = simpleFactory { MapViewModel(app.meteoRepository) },
                )

                val authState by authViewModel.uiState.collectAsState()
                val mapState by mapViewModel.uiState.collectAsState()
                var showRegister by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(authState.isSignedIn) {
                    if (authState.isSignedIn) {
                        showRegister = false
                        mapViewModel.ensureStationsLoaded()
                    } else {
                        mapViewModel.resetSession()
                    }
                }

                if (authState.isSignedIn) {
                    MapScreen(
                        uiState = mapState,
                        onSearchQueryChange = mapViewModel::onSearchQueryChange,
                        onStationSelected = mapViewModel::onStationSelected,
                        onClearSelection = mapViewModel::clearSelection,
                        onRetryStations = mapViewModel::retryStations,
                        onRetryObservation = mapViewModel::retryObservation,
                        onSignOut = {
                            mapViewModel.resetSession()
                            authViewModel.signOut()
                        },
                    )
                } else if (showRegister) {
                    RegisterScreen(
                        uiState = authState,
                        onRegister = authViewModel::register,
                        onNavigateToSignIn = { showRegister = false },
                        onClearError = authViewModel::clearError,
                    )
                } else {
                    SignInScreen(
                        uiState = authState,
                        onSignIn = authViewModel::signIn,
                        onNavigateToRegister = { showRegister = true },
                        onClearError = authViewModel::clearError,
                    )
                }
            }
        }
    }
}

private inline fun <reified T : ViewModel> simpleFactory(
    crossinline create: () -> T,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM {
        @Suppress("UNCHECKED_CAST")
        return create() as VM
    }
}
