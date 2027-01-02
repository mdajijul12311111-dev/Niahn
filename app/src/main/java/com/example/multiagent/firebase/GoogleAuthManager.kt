package com.example.multiagent.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

internal fun resolveGoogleSignInErrorMessage(context: Context, error: Throwable): String {
  val rawMessage = error.message.orEmpty()
  return when (error) {
    is NoCredentialException -> context.getString(R.string.firebase_auth_error_no_credential)
    is GetCredentialProviderConfigurationException ->
      context.getString(R.string.firebase_auth_error_provider_config)
    is GetCredentialUnsupportedException ->
      context.getString(R.string.firebase_auth_error_unsupported)
    is GetCredentialInterruptedException ->
      context.getString(R.string.firebase_auth_error_interrupted)
    is GoogleIdTokenParsingException ->
      context.getString(R.string.firebase_auth_error_unexpected_credential)
    is FirebaseNetworkException, is IOException ->
      context.getString(R.string.firebase_auth_error_network)
    is FirebaseAuthException ->
      when (error.errorCode) {
        "ERROR_USER_DISABLED" -> context.getString(R.string.firebase_auth_error_user_disabled)
        "ERROR_TOO_MANY_REQUESTS" ->
          context.getString(R.string.firebase_auth_error_too_many_requests)
        "ERROR_NETWORK_REQUEST_FAILED" ->
          context.getString(R.string.firebase_auth_error_network)
        else ->
          context.getString(R.string.firebase_auth_error_firebase_auth, error.errorCode)
      }
    is GetCredentialException ->
      when {
        isDeveloperConfigMismatch(rawMessage) ->
          context.getString(R.string.firebase_auth_error_developer_config)
        isNetworkHint(rawMessage) ->
          context.getString(R.string.firebase_auth_error_network)
        else -> context.getString(R.string.firebase_auth_error_generic)
      }
    else ->
      when {
        isDeveloperConfigMismatch(rawMessage) ->
          context.getString(R.string.firebase_auth_error_developer_config)
        isNetworkHint(rawMessage) ->
          context.getString(R.string.firebase_auth_error_network)
        else -> context.getString(R.string.firebase_auth_error_generic)
      }
  }
}

private fun isDeveloperConfigMismatch(message: String): Boolean {
  val lower = message.lowercase()
  return lower.contains("developer_error") ||
    lower.contains("developer console") ||
    lower.contains("10:") ||
    lower.contains("sha-1") ||
    lower.contains("sha1") ||
    lower.contains("28444")
}

private fun isNetworkHint(message: String): Boolean {
  val lower = message.lowercase()
  return lower.contains("network") || lower.contains("timeout") || lower.contains("offline")
}

private fun extractDiagnosticCode(error: Throwable): String {
  val parts = mutableListOf(error::class.java.simpleName)
  if (error is FirebaseAuthException && error.errorCode.isNotBlank()) {
    parts += "code=${error.errorCode}"
  }
  if (error is GetCredentialException && error.type.isNotBlank()) {
    parts += "type=${error.type}"
  }
  val statusCode = extractStatusCode(error) ?: error.cause?.let { extractStatusCode(it) }
  if (statusCode != null) {
    parts += "statusCode=$statusCode"
  }
  return parts.joinToString(" | ")
}

private fun extractStatusCode(error: Throwable): Int? =
  runCatching { error.javaClass.getMethod("getStatusCode").invoke(error) as? Int }.getOrNull()

private fun showAuthDebugToast(context: Context, stage: String, detail: String) {
  runCatching {
    Toast.makeText(context.applicationContext, "Auth [$stage]: $detail", Toast.LENGTH_LONG).show()
  }
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  val auth = runCatching { Firebase.auth }.getOrNull() ?: run {
    onUnauthenticated()
    return
  }
  if (auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val activity = context.findActivity() ?: run {
    onUnauthenticated()
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onUnauthenticated()
      return
    }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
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
    } catch (e: Exception) {
      Log.w(AUTH_TAG, "[autoSignIn] skipped: ${extractDiagnosticCode(e)} msg=${e.message}")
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
  onAuthCancelled: () -> Unit = {},
) {
  val activity = context.findActivity() ?: run {
    onAuthError(context.getString(R.string.firebase_auth_error_no_activity))
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError(context.getString(R.string.firebase_auth_error_missing_client_id))
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    var stage = "getCredential"
    try {
      Log.d(AUTH_TAG, "[$stage] launching Credential Manager picker")
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val detail = "cred=${cred::class.java.simpleName} type=${cred.type}"
        Log.e(AUTH_TAG, "[$stage] unexpected credential: $detail")
        showAuthDebugToast(context, stage, detail)
        onAuthError("${context.getString(R.string.firebase_auth_error_unexpected_credential)}\n[$stage] $detail")
        return@launch
      }

      stage = "idToken"
      val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
      if (token.isBlank()) {
        val detail = "empty_id_token"
        Log.e(AUTH_TAG, "[$stage] GoogleIdTokenCredential returned blank idToken")
        showAuthDebugToast(context, stage, detail)
        onAuthError("${context.getString(R.string.firebase_auth_error_empty_id_token)}\n[$stage] $detail")
        return@launch
      }
      Log.d(AUTH_TAG, "[$stage] received non-empty idToken (length=${token.length})")

      stage = "signInWithCredential"
      val authResult =
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
      if (authResult.user == null) {
        val detail = "null_firebase_user"
        Log.e(AUTH_TAG, "[$stage] signInWithCredential completed but user is null")
        showAuthDebugToast(context, stage, detail)
        onAuthError("${context.getString(R.string.firebase_auth_error_null_user)}\n[$stage] $detail")
        return@launch
      }

      Log.i(AUTH_TAG, "[$stage] Firebase sign-in succeeded (hasUser=true)")
      onAuthSuccess()
    } catch (e: GetCredentialCancellationException) {
      val detail = "type=${e.type} msg=${e.message ?: "cancelled"}"
      Log.w(AUTH_TAG, "[$stage] flow cancelled/dismissed: $detail", e)
      showAuthDebugToast(context, stage, "cancelled ($detail)")
      onAuthCancelled()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val diagnostic = extractDiagnosticCode(e)
      Log.e(AUTH_TAG, "[$stage] failed: $diagnostic msg=${e.message}", e)
      showAuthDebugToast(context, stage, diagnostic)
      val userMessage = resolveGoogleSignInErrorMessage(context, e)
      onAuthError("$userMessage\n[$stage] $diagnostic")
    }
  }
}

fun signOutWithCleanup(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
      } finally {
        runCatching { Firebase.auth.signOut() }
        onSignOutComplete()
      }
    }
  }
}
