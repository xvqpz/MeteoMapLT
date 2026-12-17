package lt.meteomap.app.ui

import android.util.Patterns
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import lt.meteomap.app.R
import lt.meteomap.app.data.AuthRepository

data class AuthUiState(
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    @param:StringRes val errorResId: Int? = null,
)

class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isSignedIn = authRepository.isSignedIn),
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.authStateFlow.collect { signedIn ->
                _uiState.update { it.copy(isSignedIn = signedIn) }
            }
        }
    }

    fun signIn(email: String, password: String) {
        val trimmedEmail = email.trim()
        val validationError = validateCredentials(trimmedEmail, password)
        if (validationError != null) {
            _uiState.update { it.copy(errorResId = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorResId = null) }
            runCatching {
                authRepository.signIn(trimmedEmail, password)
            }.onSuccess {
                _uiState.update { it.copy(isLoading = false, errorResId = null) }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorResId = mapAuthError(throwable, isRegister = false),
                    )
                }
            }
        }
    }

    fun register(email: String, password: String, repeatPassword: String) {
        val trimmedEmail = email.trim()
        val validationError = validateRegistration(trimmedEmail, password, repeatPassword)
        if (validationError != null) {
            _uiState.update { it.copy(errorResId = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorResId = null) }
            runCatching {
                authRepository.register(trimmedEmail, password)
            }.onSuccess {
                _uiState.update { it.copy(isLoading = false, errorResId = null) }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorResId = mapAuthError(throwable, isRegister = true),
                    )
                }
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
        _uiState.update { it.copy(errorResId = null, isLoading = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorResId = null) }
    }

    private fun validateCredentials(email: String, password: String): Int? {
        if (email.isEmpty() || password.isEmpty()) return R.string.error_empty_fields
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return R.string.error_invalid_email
        return null
    }

    private fun validateRegistration(
        email: String,
        password: String,
        repeatPassword: String,
    ): Int? {
        if (email.isEmpty() || password.isEmpty() || repeatPassword.isEmpty()) {
            return R.string.error_empty_fields
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return R.string.error_invalid_email
        if (password.length < MIN_PASSWORD_LENGTH) return R.string.error_password_too_short
        if (password != repeatPassword) return R.string.error_passwords_mismatch
        return null
    }

    private fun mapAuthError(throwable: Throwable, isRegister: Boolean): Int = when (throwable) {
        is FirebaseNetworkException -> R.string.error_offline
        is FirebaseAuthWeakPasswordException -> R.string.error_password_too_short
        is FirebaseAuthUserCollisionException -> R.string.error_email_in_use
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> R.string.error_invalid_credentials
        else -> if (isRegister) R.string.error_register_failed else R.string.error_auth_failed
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 6
    }
}
