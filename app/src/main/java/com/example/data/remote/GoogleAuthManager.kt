package com.example.data.remote

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import kotlin.coroutines.resume

private const val TAG = "GoogleAuthManager"

const val REGISTERED_OAUTH_SHA1 = "E2:A7:EB:C7:6C:16:7B:32:1D:A1:F4:76:23:DE:91:30:3F:C2:A7:89"

sealed interface GoogleAuthResult {
    data class Authorized(val accessToken: String, val accountEmail: String?) : GoogleAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : GoogleAuthResult
    data class SigningMismatch(
        val statusCode: Int,
        val actualSha1: String,
        val expectedSha1: String
    ) : GoogleAuthResult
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

object ApkSigningInspector {
    @Suppress("DEPRECATION")
    fun getSigningSha1(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return null
                val sigs = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return null

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { b -> "%02X".format(b) }
        }.getOrNull()
    }

    fun diagnoseApiError(
        statusCode: Int,
        actualSha1: String?,
        expectedSha1: String = REGISTERED_OAUTH_SHA1
    ): GoogleAuthResult {
        val isSigningRelatedCode = statusCode == CommonStatusCodes.INTERNAL_ERROR ||
            statusCode == CommonStatusCodes.DEVELOPER_ERROR
        if (isSigningRelatedCode &&
            !actualSha1.isNullOrBlank() &&
            !actualSha1.equals(expectedSha1, ignoreCase = true)
        ) {
            return GoogleAuthResult.SigningMismatch(
                statusCode = statusCode,
                actualSha1 = actualSha1,
                expectedSha1 = expectedSha1
            )
        }
        return GoogleAuthResult.Error(
            when (statusCode) {
                CommonStatusCodes.INTERNAL_ERROR ->
                    "Google authorization failed (code 8). Verify this APK's signing SHA-1 and that your Google account is listed as an OAuth Test User."
                CommonStatusCodes.DEVELOPER_ERROR ->
                    "Google OAuth configuration mismatch (code 10). Check package name and SHA-1 fingerprint."
                CommonStatusCodes.CANCELED ->
                    "Google Workspace sign-in was cancelled."
                CommonStatusCodes.NETWORK_ERROR ->
                    "Network error connecting to Google. Check your internet connection."
                else ->
                    "Google authorization failed (code $statusCode)."
            }
        )
    }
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
                    if (!continuation.isActive) return@addOnFailureListener
                    if (e is ApiException) {
                        val sha1 = ApkSigningInspector.getSigningSha1(activity)
                        continuation.resume(ApkSigningInspector.diagnoseApiError(e.statusCode, sha1))
                    } else {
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
            return GoogleAuthResult.Error("Google Workspace authorization was cancelled.")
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
            Log.e(TAG, "Failed to parse authorization intent (status=${e.statusCode})", e)
            val sha1 = ApkSigningInspector.getSigningSha1(context)
            ApkSigningInspector.diagnoseApiError(e.statusCode, sha1)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error parsing authorization intent", e)
            GoogleAuthResult.Error(e.localizedMessage ?: "Authorization failed.")
        }
    }
}
