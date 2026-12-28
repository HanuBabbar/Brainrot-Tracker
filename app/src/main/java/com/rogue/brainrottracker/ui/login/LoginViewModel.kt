package com.rogue.brainrottracker.ui.login

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.rogue.brainrottracker.data.preferences.AuthMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.NetworkClient
import com.rogue.brainrottracker.data.repository.UsageRepository
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable

class LoginViewModel(
    private val userSettings: UserSettings,
    private val usageRepository: UsageRepository,
) : ViewModel() {

    companion object {
        private const val TAG = "LoginViewModel"
        private const val SERVER_CLIENT_ID =
            "364383832109-mdhbmh2o7ehu6akht2s46vp74vb1trtc.apps.googleusercontent.com"
        private const val CREDENTIAL_TIMEOUT_MS = 60_000L
    }

    // Detached IO scope so post-login pull/sync survives navigating away from LoginScreen
    private val postLoginSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun signInWithGoogle(activity: Activity) {
        if (_uiState.value is LoginUiState.Loading) return

        viewModelScope.launch {
            _uiState.value = LoginUiState.Loading
            Log.d(TAG, "Starting Google Sign-In via GetSignInWithGoogleOption")

            val credentialManager = CredentialManager.create(activity)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(SERVER_CLIENT_ID).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = try {
                withTimeout(CREDENTIAL_TIMEOUT_MS) {
                    credentialManager.getCredential(activity, request)
                }
            } catch (e: GetCredentialCancellationException) {
                Log.d(TAG, "User cancelled Google Sign-In")
                _uiState.value = LoginUiState.Idle
                return@launch
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Google Sign-In timed out after ${CREDENTIAL_TIMEOUT_MS}ms", e)
                _uiState.value = LoginUiState.Error("Sign-in timed out — please try again.")
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialException) {
                Log.e(TAG, "Google Sign-In failed: ${e::class.simpleName}: ${e.message}", e)
                _uiState.value = LoginUiState.Error(e.message ?: "Google Sign-In failed. Please try again.")
                return@launch
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected Credential Manager failure: ${e::class.simpleName}", e)
                _uiState.value = LoginUiState.Error(e.message ?: "Sign-in failed unexpectedly. Please try again.")
                return@launch
            }

            handleSignIn(result)
        }
    }

    private suspend fun handleSignIn(result: GetCredentialResponse) {
        val credential = result.credential

        val idToken = when {
            credential is GoogleIdTokenCredential -> credential.idToken
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL -> {
                try {
                    GoogleIdTokenCredential.createFrom(credential.data).idToken
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse GoogleIdTokenCredential", e)
                    null
                }
            }
            else -> null
        }

        if (idToken.isNullOrBlank()) {
            Log.e(TAG, "Failed to extract Google ID token. Type: ${credential.type}")
            _uiState.value = LoginUiState.Error("Unexpected credential type: ${credential.type}")
            return
        }

        Log.d(TAG, "ID token received; authenticating with server")

        try {
            val url = "${NetworkClient.BASE_URL}auth/google"
            val response = NetworkClient.client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(mapOf("idToken" to idToken))
            }

            if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.Created) {
                Log.e(TAG, "Server auth failed with status: ${response.status}")
                _uiState.value = LoginUiState.Error("Server rejected login: ${response.status}")
                return
            }

            val authResponse = try {
                response.body<AuthResponse>()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse auth response body", e)
                null
            }

            val user = authResponse?.user
            if (user == null || user.userId.isBlank()) {
                Log.e(TAG, "Auth response missing valid user.userId")
                _uiState.value = LoginUiState.Error("Invalid server response during login.")
                return
            }

            userSettings.setUserId(user.userId)
            user.friendCode?.let { userSettings.setFriendCode(it) }
            userSettings.setUserName(user.name)
            userSettings.setAuthMode(AuthMode.LOGGED_IN)

            Log.d(TAG, "Server auth succeeded; transitioning to Success and scheduling background sync")
            _uiState.value = LoginUiState.Success

            // Non-blocking background sync so slow Render responses / pull never freeze login UI
            postLoginSyncScope.launch {
                try {
                    usageRepository.pullData()
                    Log.d(TAG, "Post-login pull complete")
                    usageRepository.syncData()
                    Log.d(TAG, "Post-login sync complete")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Post-login sync failed (non-fatal)", e)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Network error during auth: ${e::class.simpleName}", e)
            _uiState.value = LoginUiState.Error("Could not connect to server: ${e.message}")
        }
    }

    fun reportError(message: String) {
        _uiState.value = LoginUiState.Error(message)
    }

    fun resetState() {
        _uiState.value = LoginUiState.Idle
    }
}

// Response models for auth
@Serializable
data class AuthUserInfo(
    val userId: String,
    val name: String,
    val emailId: String,
    val friendCode: String? = null,
)

@Serializable
data class AuthResponse(
    val message: String,
    val user: AuthUserInfo,
)

sealed class LoginUiState {
    object Idle : LoginUiState()
    object Loading : LoginUiState()
    object Success : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}
