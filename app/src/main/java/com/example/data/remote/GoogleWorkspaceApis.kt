package com.example.data.remote

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// -------------------- Google Calendar API v3 DTOs --------------------

@JsonClass(generateAdapter = true)
data class GoogleCalendarListResponse(
    val items: List<GoogleCalendarListItem>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleCalendarListItem(
    val id: String,
    val summary: String? = null,
    val colorId: String? = null,
    val primary: Boolean? = false,
    val selected: Boolean? = true,
    val timeZone: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleEventsListResponse(
    val items: List<GoogleEventDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleEventDto(
    val id: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val location: String? = null,
    val colorId: String? = null,
    val eventType: String? = null,
    val hangoutLink: String? = null,
    val start: GoogleEventDateTime? = null,
    val end: GoogleEventDateTime? = null,
    val recurrence: List<String>? = null,
    val attendees: List<GoogleAttendeeDto>? = null,
    val attachments: List<GoogleAttachmentDto>? = null,
    val conferenceData: GoogleConferenceDataDto? = null
)

@JsonClass(generateAdapter = true)
data class GoogleEventDateTime(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleAttendeeDto(
    val email: String? = null,
    val displayName: String? = null,
    val responseStatus: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleAttachmentDto(
    val fileUrl: String,
    val title: String? = null,
    val mimeType: String? = null,
    val fileId: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleConferenceDataDto(
    val createRequest: GoogleCreateConferenceRequestDto? = null
)

@JsonClass(generateAdapter = true)
data class GoogleCreateConferenceRequestDto(
    val requestId: String
)

@JsonClass(generateAdapter = true)
data class FreeBusyRequestDto(
    val timeMin: String,
    val timeMax: String,
    val timeZone: String,
    val items: List<FreeBusyItemIdDto>
)

@JsonClass(generateAdapter = true)
data class FreeBusyItemIdDto(
    val id: String
)

@JsonClass(generateAdapter = true)
data class FreeBusyResponseDto(
    val calendars: Map<String, FreeBusyCalendarDto>? = emptyMap()
)

@JsonClass(generateAdapter = true)
data class FreeBusyCalendarDto(
    val busy: List<FreeBusyPeriodDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class FreeBusyPeriodDto(
    val start: String,
    val end: String
)

// -------------------- Google Tasks API v1 DTOs --------------------

@JsonClass(generateAdapter = true)
data class GoogleTaskListsResponse(
    val items: List<GoogleTaskListDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleTaskListDto(
    val id: String,
    val title: String? = null
)

@JsonClass(generateAdapter = true)
data class GoogleTasksListResponse(
    val items: List<GoogleTaskDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleTaskDto(
    val id: String? = null,
    val title: String? = null,
    val notes: String? = null,
    val due: String? = null,
    val status: String? = null
)

// -------------------- Gmail API v1 DTOs --------------------

@JsonClass(generateAdapter = true)
data class GmailMessagesListResponse(
    val messages: List<GmailMessageRefDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GmailMessageRefDto(
    val id: String,
    val threadId: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageDetailDto(
    val id: String,
    val snippet: String? = null,
    val internalDate: String? = null,
    val payload: GmailPayloadDto? = null
)

@JsonClass(generateAdapter = true)
data class GmailPayloadDto(
    val headers: List<GmailHeaderDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class GmailHeaderDto(
    val name: String? = null,
    val value: String? = null
)

// -------------------- Google Drive API v3 DTOs --------------------

@JsonClass(generateAdapter = true)
data class DriveFilesListResponse(
    val files: List<DriveFileDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DriveFileDto(
    val id: String,
    val name: String? = null,
    val mimeType: String? = null,
    val webViewLink: String? = null,
    val modifiedTime: String? = null
)

// -------------------- Retrofit Interfaces --------------------

interface GoogleCalendarApi {
    @GET("calendar/v3/users/me/calendarList")
    suspend fun listCalendars(
        @Header("Authorization") bearerToken: String
    ): GoogleCalendarListResponse

    @GET("calendar/v3/calendars/{calendarId}/events")
    suspend fun listEvents(
        @Header("Authorization") bearerToken: String,
        @Path("calendarId") calendarId: String,
        @Query("timeMin") timeMin: String,
        @Query("timeMax") timeMax: String,
        @Query("singleEvents") singleEvents: Boolean = true,
        @Query("orderBy") orderBy: String = "startTime",
        @Query("maxResults") maxResults: Int = 250
    ): GoogleEventsListResponse

    @POST("calendar/v3/calendars/{calendarId}/events")
    suspend fun createEvent(
        @Header("Authorization") bearerToken: String,
        @Path("calendarId") calendarId: String,
        @Query("conferenceDataVersion") conferenceDataVersion: Int = 1,
        @Query("supportsAttachments") supportsAttachments: Boolean = true,
        @Body body: GoogleEventDto
    ): GoogleEventDto

    @PUT("calendar/v3/calendars/{calendarId}/events/{eventId}")
    suspend fun updateEvent(
        @Header("Authorization") bearerToken: String,
        @Path("calendarId") calendarId: String,
        @Path("eventId") eventId: String,
        @Query("supportsAttachments") supportsAttachments: Boolean = true,
        @Body body: GoogleEventDto
    ): GoogleEventDto

    @DELETE("calendar/v3/calendars/{calendarId}/events/{eventId}")
    suspend fun deleteEvent(
        @Header("Authorization") bearerToken: String,
        @Path("calendarId") calendarId: String,
        @Path("eventId") eventId: String
    )

    @POST("calendar/v3/freeBusy")
    suspend fun queryFreeBusy(
        @Header("Authorization") bearerToken: String,
        @Body body: FreeBusyRequestDto
    ): FreeBusyResponseDto
}

interface GoogleTasksApi {
    @GET("tasks/v1/users/@me/lists")
    suspend fun listTaskLists(
        @Header("Authorization") bearerToken: String
    ): GoogleTaskListsResponse

    @GET("tasks/v1/lists/{taskListId}/tasks")
    suspend fun listTasks(
        @Header("Authorization") bearerToken: String,
        @Path("taskListId") taskListId: String,
        @Query("showCompleted") showCompleted: Boolean = true,
        @Query("maxResults") maxResults: Int = 100
    ): GoogleTasksListResponse

    @POST("tasks/v1/lists/{taskListId}/tasks")
    suspend fun createTask(
        @Header("Authorization") bearerToken: String,
        @Path("taskListId") taskListId: String,
        @Body task: GoogleTaskDto
    ): GoogleTaskDto

    @PATCH("tasks/v1/lists/{taskListId}/tasks/{taskId}")
    suspend fun patchTask(
        @Header("Authorization") bearerToken: String,
        @Path("taskListId") taskListId: String,
        @Path("taskId") taskId: String,
        @Body task: GoogleTaskDto
    ): GoogleTaskDto

    @DELETE("tasks/v1/lists/{taskListId}/tasks/{taskId}")
    suspend fun deleteTask(
        @Header("Authorization") bearerToken: String,
        @Path("taskListId") taskListId: String,
        @Path("taskId") taskId: String
    )
}

interface GmailApi {
    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 12
    ): GmailMessagesListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") bearerToken: String,
        @Path("id") messageId: String,
        @Query("format") format: String = "metadata",
        @Query("metadataHeaders") headers: List<String> = listOf("Subject", "From", "Date")
    ): GmailMessageDetailDto
}

interface GoogleDriveApi {
    @GET("drive/v3/files")
    suspend fun listFiles(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String = "trashed = false",
        @Query("pageSize") pageSize: Int = 20,
        @Query("fields") fields: String = "files(id,name,mimeType,webViewLink,modifiedTime)",
        @Query("orderBy") orderBy: String = "modifiedTime desc"
    ): DriveFilesListResponse
}

object GoogleApiFactory {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .build()
    }

    private fun buildRetrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val calendarApi: GoogleCalendarApi by lazy {
        buildRetrofit("https://www.googleapis.com/").create(GoogleCalendarApi::class.java)
    }

    val tasksApi: GoogleTasksApi by lazy {
        buildRetrofit("https://tasks.googleapis.com/").create(GoogleTasksApi::class.java)
    }

    val gmailApi: GmailApi by lazy {
        buildRetrofit("https://gmail.googleapis.com/").create(GmailApi::class.java)
    }

    val driveApi: GoogleDriveApi by lazy {
        buildRetrofit("https://www.googleapis.com/").create(GoogleDriveApi::class.java)
    }
}
