package com.example.data.remote

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val TAG = "GoogleAuthManager"

sealed interface GoogleAuthResult {
    data class Authorized(val accessToken: String, val accountEmail: String?) : GoogleAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : GoogleAuthResult
    data class Error(val message: String) : GoogleAuthResult
}

object GoogleWorkspaceScopes {
    val ALL = listOf(
        Scope("https://www.googleapis.com/auth/calendar"),
        Scope("https://www.googleapis.com/auth/tasks"),
        Scope("https://www.googleapis.com/auth/gmail.readonly"),
        Scope("https://www.googleapis.com/auth/drive.readonly")
    )
}

interface GoogleWorkspaceAuthClient {
    suspend fun requestAuthorization(activity: Activity): GoogleAuthResult
    fun parseAuthorizationResult(context: Context, intent: Intent?): GoogleAuthResult
}

class PlayServicesGoogleAuthManager : GoogleWorkspaceAuthClient {

    override suspend fun requestAuthorization(activity: Activity): GoogleAuthResult =
        suspendCancellableCoroutine { continuation ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(GoogleWorkspaceScopes.ALL)
                .build()

            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (!continuation.isActive) return@addOnSuccessListener
                    if (result.hasResolution()) {
                        val pending = result.pendingIntent
                        if (pending != null) {
                            continuation.resume(GoogleAuthResult.NeedsConsent(pending))
                        } else {
                            continuation.resume(
                                GoogleAuthResult.Error("Authorization requires consent, but no consent prompt was returned.")
                            )
                        }
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) {
                            val email = result.toGoogleSignInAccount()?.email
                            continuation.resume(GoogleAuthResult.Authorized(token, email))
                        } else {
                            continuation.resume(
                                GoogleAuthResult.Error("No OAuth access token returned by Google Play Services.")
                            )
                        }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Google Workspace authorization failed", e)
                    if (continuation.isActive) {
                        continuation.resume(
                            GoogleAuthResult.Error(
                                e.localizedMessage ?: "Unable to connect Google account on this device."
                            )
                        )
                    }
                }
        }

    override fun parseAuthorizationResult(context: Context, intent: Intent?): GoogleAuthResult {
        if (intent == null) {
            return GoogleAuthResult.Error("Google authorization was cancelled.")
        }
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intent)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                val email = result.toGoogleSignInAccount()?.email
                GoogleAuthResult.Authorized(token, email)
            } else {
                GoogleAuthResult.Error("Access token was missing after consent.")
            }
        } catch (e: ApiException) {
            Log.e(TAG, "Failed to parse authorization intent", e)
            GoogleAuthResult.Error("Authorization cancelled or failed (code ${e.statusCode}).")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error parsing authorization intent", e)
            GoogleAuthResult.Error(e.localizedMessage ?: "Authorization failed.")
        }
    }
}
