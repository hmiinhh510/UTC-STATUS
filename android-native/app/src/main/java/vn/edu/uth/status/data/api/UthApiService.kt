package vn.edu.uth.status.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import vn.edu.uth.status.data.model.*

interface UthApiService {
    @GET("api/mobile_auth.php")
    suspend fun getPublicInfo(
        @Query("action") action: String = "public_info"
    ): Response<PublicInfoResponse>

    @GET("api/mobile_auth.php")
    suspend fun getMe(
        @Query("action") action: String = "me"
    ): Response<AuthMeResponse>

    @POST("api/mobile_auth.php")
    suspend fun login(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<AuthLoginResponse>

    @POST("api/mobile_auth.php")
    suspend fun requestOtp(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<OtpChallengeResponse>

    @POST("api/mobile_auth.php")
    suspend fun verifyRegisterOtp(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<AuthLoginResponse>

    @POST("api/mobile_auth.php")
    suspend fun simpleAuthAction(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<SimpleActionResponse>

    @GET("api/status.php")
    suspend fun getStatus(): Response<StatusResponse>

    @GET("api/uptime.php")
    suspend fun getServiceUptime(
        @Query("service_id") serviceId: Int
    ): Response<UptimeResponse>

    @GET("api/maintenances.php")
    suspend fun getMaintenances(
        @Query("tab") tab: String = "all"
    ): Response<MaintenancesResponse>

    @GET("api/incidents.php")
    suspend fun getIncidents(
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 30
    ): Response<IncidentsResponse>

    @POST("api/report_incident.php")
    suspend fun reportIncident(
        @Body body: ReportIncidentRequest
    ): Response<ReportIncidentResponse>

    @GET("api/my_reports.php")
    suspend fun getMyReports(
        @Query("status") status: String = "all"
    ): Response<MyReportsResponse>

    @GET("api/it_channel.php")
    suspend fun getItAnnouncements(): Response<ItChannelResponse>

    @POST("api/subscribe.php")
    suspend fun subscribe(
        @Body body: SubscribeRequest
    ): Response<SubscribeResponse>

    @POST("api/ai_chat.php")
    suspend fun sendAiChat(
        @Body body: AiChatRequest
    ): Response<AiChatResponse>

    @GET("api/incident_queue.php")
    suspend fun getFifoQueue(
        @Query("status") status: String = "all"
    ): Response<FifoQueueResponse>

    @POST("api/incident_queue.php")
    suspend fun updateFifoStatus(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<SimpleActionResponse>

    @GET("api/mobile_admin.php")
    suspend fun getAdminDashboard(
        @Query("action") action: String = "dashboard"
    ): Response<AdminDashboardResponse>

    @POST("api/mobile_admin.php")
    suspend fun postAdminAction(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<SimpleActionResponse>
}
