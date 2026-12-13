package com.example

import android.Manifest
import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.ai.FirebaseAiSchedulerService
import com.example.data.ai.configureAppCheck
import com.example.data.local.AndroidDeviceCalendarSyncManager
import com.example.data.local.MyCalendarDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.GoogleApiFactory
import com.example.data.remote.GoogleAuthResult
import com.example.data.remote.PlayServicesGoogleAuthManager
import com.example.data.repository.MyCalendarRepository
import com.example.domain.AndroidAppIntegrationLauncher
import com.example.ui.MyCalendarApp
import com.example.ui.MyCalendarViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val authManager = PlayServicesGoogleAuthManager()

    private val deviceCalendarSync by lazy {
        AndroidDeviceCalendarSyncManager(applicationContext)
    }

    private val calendarViewModel: MyCalendarViewModel by lazy {
        val db = MyCalendarDatabase.getInstance(applicationContext)
        val prefs = UserPreferencesRepository(applicationContext)
        val aiService = FirebaseAiSchedulerService()
        val repo = MyCalendarRepository(
            calendarDao = db.calendarDao(),
            taskDao = db.taskDao(),
            templateDao = db.templateDao(),
            preferencesStore = prefs,
            calendarApi = GoogleApiFactory.calendarApi,
            tasksApi = GoogleApiFactory.tasksApi,
            gmailApi = GoogleApiFactory.gmailApi,
            driveApi = GoogleApiFactory.driveApi,
            aiAssistant = aiService,
            deviceCalendarSync = deviceCalendarSync
        )
        val launcher = AndroidAppIntegrationLauncher(applicationContext)
        ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MyCalendarViewModel(repo, aiService, launcher) as T
                }
            }
        )[MyCalendarViewModel::class.java]
    }

    private fun handleAuthResult(result: GoogleAuthResult) {
        when (result) {
            is GoogleAuthResult.Authorized -> {
                calendarViewModel.onGoogleAuthorized(result.accessToken, result.accountEmail)
            }
            is GoogleAuthResult.SigningMismatch -> {
                calendarViewModel.showOAuthSigningDiagnostic(
                    statusCode = result.statusCode,
                    actualSha1 = result.actualSha1,
                    expectedSha1 = result.expectedSha1
                )
            }
            is GoogleAuthResult.Error -> {
                calendarViewModel.showSnackbar(result.message)
            }
            is GoogleAuthResult.NeedsConsent -> Unit
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge Material You rendering
        enableEdgeToEdge()

        setContent {
            val scope = rememberCoroutineScope()

            // Automatically sync previously chosen accounts on startup if permission is already granted
            LaunchedEffect(Unit) {
                val hasRead = deviceCalendarSync.hasReadPermission()
                calendarViewModel.onDeviceCalendarPermissionChanged(
                    granted = hasRead,
                    triggerSync = hasRead,
                    promptAccountPicker = false
                )
            }

            val calendarPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val readGranted = permissions[Manifest.permission.READ_CALENDAR] == true ||
                    deviceCalendarSync.hasReadPermission()
                if (readGranted) {
                    // Always open Account Picker right after permission is granted so user picks account(s)
                    calendarViewModel.onDeviceCalendarPermissionChanged(
                        granted = true,
                        triggerSync = false,
                        promptAccountPicker = true
                    )
                } else {
                    calendarViewModel.onDeviceCalendarPermissionChanged(
                        granted = false,
                        triggerSync = false,
                        promptAccountPicker = false
                    )
                    calendarViewModel.showSnackbar(
                        "Allow Calendar access to choose and sync your Google Calendar accounts."
                    )
                }
            }

            val authConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { activityResult ->
                if (activityResult.resultCode == Activity.RESULT_OK) {
                    handleAuthResult(authManager.parseAuthorizationResult(this, activityResult.data))
                } else {
                    val parsed = activityResult.data?.let {
                        authManager.parseAuthorizationResult(this, it)
                    }
                    if (parsed is GoogleAuthResult.SigningMismatch) {
                        handleAuthResult(parsed)
                    } else if (parsed is GoogleAuthResult.Error) {
                        calendarViewModel.showSnackbar(parsed.message)
                    } else {
                        calendarViewModel.showSnackbar("Google Workspace sign-in was cancelled.")
                    }
                }
            }

            MyCalendarApp(
                viewModel = calendarViewModel,
                onConnectOrSyncCalendar = {
                    if (deviceCalendarSync.hasReadPermission()) {
                        // Pop up the Account Picker so the user can choose which Google account(s) to sync
                        calendarViewModel.onDeviceCalendarPermissionChanged(
                            granted = true,
                            triggerSync = false,
                            promptAccountPicker = true
                        )
                    } else {
                        calendarPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    }
                },
                onRequestGoogleAuthorization = {
                    scope.launch {
                        when (val result = authManager.requestAuthorization(this@MainActivity)) {
                            is GoogleAuthResult.NeedsConsent -> {
                                val req = IntentSenderRequest.Builder(result.pendingIntent.intentSender).build()
                                authConsentLauncher.launch(req)
                            }
                            else -> handleAuthResult(result)
                        }
                    }
                }
            )
        }
    }
}
