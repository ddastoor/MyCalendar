package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.ai.FirebaseAiSchedulerService
import com.example.data.ai.configureAppCheck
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
            aiAssistant = aiService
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge Material You rendering
        enableEdgeToEdge()

        setContent {
            val scope = rememberCoroutineScope()
            val authConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { activityResult ->
                if (activityResult.resultCode == Activity.RESULT_OK) {
                    when (val parsed = authManager.parseAuthorizationResult(this, activityResult.data)) {
                        is GoogleAuthResult.Authorized -> {
                            calendarViewModel.onGoogleAuthorized(parsed.accessToken, parsed.accountEmail)
                        }
                        is GoogleAuthResult.Error -> {
                            calendarViewModel.showSnackbar(parsed.message)
                        }
                        is GoogleAuthResult.NeedsConsent -> Unit
                    }
                } else {
                    calendarViewModel.showSnackbar("Google Calendar authorization was cancelled.")
                }
            }

            MyCalendarApp(
                viewModel = calendarViewModel,
                onRequestGoogleAuthorization = {
                    scope.launch {
                        when (val result = authManager.requestAuthorization(this@MainActivity)) {
                            is GoogleAuthResult.Authorized -> {
                                calendarViewModel.onGoogleAuthorized(result.accessToken, result.accountEmail)
                            }
                            is GoogleAuthResult.NeedsConsent -> {
                                val req = IntentSenderRequest.Builder(result.pendingIntent.intentSender).build()
                                authConsentLauncher.launch(req)
                            }
                            is GoogleAuthResult.Error -> {
                                calendarViewModel.showSnackbar(result.message)
                            }
                        }
                    }
                }
            )
        }
    }
}
