package vn.edu.uth.status.data.model

import com.google.gson.annotations.SerializedName

data class UserDto(
    val id: Int = 0,
    val username: String = "",
    @SerializedName("full_name") val fullName: String = "",
    val email: String = "",
    val role: String = "student",
    val status: String = "active",
    @SerializedName("expires_at") val expiresAt: String? = null
) {
    val displayName: String
        get() = fullName.ifBlank { username }
}

data class MaintenanceLockDto(
    val locked: Boolean = false,
    val reason: String = "none",
    @SerializedName("manual_lock") val manualLock: Boolean = false,
    @SerializedName("auto_lock_on_in_progress") val autoLockOnInProgress: Boolean = false,
    val headline: String = "",
    val message: String = "",
    @SerializedName("detail_message") val detailMessage: String = "",
    @SerializedName("expected_end") val expectedEnd: String? = null,
    val maintenance: MaintenanceDto? = null
) {
    val effectiveMessage: String
        get() = detailMessage.ifBlank { message }
}

data class PublicInfoResponse(
    val success: Boolean = false,
    @SerializedName("maintenance_lock") val maintenanceLock: MaintenanceLockDto = MaintenanceLockDto(),
    @SerializedName("upcoming_maintenances") val upcomingMaintenances: List<MaintenanceDto> = emptyList(),
    @SerializedName("active_incidents") val activeIncidents: List<IncidentDto> = emptyList(),
    @SerializedName("server_time") val serverTime: String = ""
)

data class AuthLoginResponse(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val token: String? = null,
    val user: UserDto? = null,
    val locked: Boolean = false,
    val headline: String? = null,
    @SerializedName("detail_message") val detailMessage: String? = null,
    @SerializedName("expected_end") val expectedEnd: String? = null
)

data class AuthMeResponse(
    val success: Boolean = false,
    val user: UserDto? = null,
    val error: String? = null
)

data class OtpChallengeResponse(
    val success: Boolean = false,
    @SerializedName("challenge_id") val challengeId: Int = 0,
    val email: String = "",
    @SerializedName("masked_email") val maskedEmail: String = "",
    val transport: String = "",
    val message: String? = null,
    val error: String? = null,
    val suggested: String? = null
)

data class SimpleActionResponse(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    @SerializedName("maintenance_lock") val maintenanceLock: MaintenanceLockDto? = null
)

data class OverallStatusDto(
    val status: String = "operational",
    val color: String = "#22c55e",
    val message: String = "",
    val label: String = ""
)

data class StatusSummaryDto(
    @SerializedName("total_services") val totalServices: Int = 0,
    @SerializedName("operational_count") val operationalCount: Int = 0,
    @SerializedName("outage_count") val outageCount: Int = 0,
    @SerializedName("maintenance_count") val maintenanceCount: Int = 0,
    @SerializedName("degraded_count") val degradedCount: Int = 0,
    @SerializedName("avg_uptime_90d") val avgUptime90d: Double = 100.0,
    @SerializedName("active_incidents_count") val activeIncidentsCount: Int = 0,
    @SerializedName("upcoming_maintenances_count") val upcomingMaintenancesCount: Int = 0
)

data class UptimeBarDto(
    val date: String = "",
    val pct: Double = 100.0,
    val inc: Int = 0
)

data class ServiceDto(
    val id: Int = 0,
    @SerializedName("group_id") val groupId: Int = 0,
    val name: String = "",
    val description: String? = null,
    val icon: String = "fa-server",
    val status: String = "operational",
    @SerializedName("status_label") val statusLabel: String = "",
    @SerializedName("status_color") val statusColor: String = "#22c55e",
    @SerializedName("group_name") val groupName: String? = null,
    @SerializedName("uptime_90d") val uptime90d: Double = 100.0,
    @SerializedName("uptime_bars") val uptimeBars: List<UptimeBarDto> = emptyList(),
    @SerializedName("updated_at") val updatedAt: String? = null
)

data class IncidentUpdateDto(
    val id: Int = 0,
    val status: String = "",
    val message: String = "",
    @SerializedName("created_at") val createdAt: String = ""
)

data class IncidentDto(
    val id: String = "",
    val title: String = "",
    val severity: String = "minor",
    val status: String = "investigating",
    @SerializedName("started_at") val startedAt: String = "",
    @SerializedName("resolved_at") val resolvedAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("affected_services") val affectedServices: String? = null,
    @SerializedName("latest_update") val latestUpdate: String? = null,
    val updates: List<IncidentUpdateDto> = emptyList()
)

data class MaintenanceDto(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val status: String = "scheduled",
    @SerializedName("scheduled_at") val scheduledAt: String = "",
    @SerializedName("expected_end") val expectedEnd: String = "",
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("affected_services") val affectedServices: String? = null
)

data class StatusResponse(
    val overall: OverallStatusDto = OverallStatusDto(),
    val summary: StatusSummaryDto = StatusSummaryDto(),
    val services: List<ServiceDto> = emptyList(),
    @SerializedName("active_incidents") val activeIncidents: List<IncidentDto> = emptyList(),
    @SerializedName("upcoming_maintenances") val upcomingMaintenances: List<MaintenanceDto> = emptyList(),
    @SerializedName("server_time") val serverTime: String = ""
)

data class UptimeDayDto(
    val date: String = "",
    @SerializedName("uptime_pct") val uptimePct: Double = 100.0,
    @SerializedName("incident_count") val incidentCount: Int = 0
)

data class UptimeSummaryDto(
    @SerializedName("avg_uptime_pct") val avgUptimePct: Double = 100.0,
    @SerializedName("total_incidents_90d") val totalIncidents90d: Int = 0,
    @SerializedName("total_downtime_minutes") val totalDowntimeMinutes: Int = 0
)

data class UptimeResponse(
    val service: ServiceDto? = null,
    val summary: UptimeSummaryDto = UptimeSummaryDto(),
    val daily: List<UptimeDayDto> = emptyList(),
    val incidents: List<IncidentDto> = emptyList()
)

data class MaintenancesResponse(
    val data: List<MaintenanceDto> = emptyList(),
    val upcoming: List<MaintenanceDto> = emptyList(),
    val past: List<MaintenanceDto> = emptyList()
)

data class IncidentsResponse(
    val incidents: List<IncidentDto> = emptyList()
)

data class ReportIncidentRequest(
    @SerializedName("reporter_name") val reporterName: String,
    @SerializedName("student_code") val studentCode: String,
    @SerializedName("reporter_email") val reporterEmail: String,
    val location: String,
    val title: String,
    val description: String,
    @SerializedName("service_id") val serviceId: Int?,
    val severity: String,
    @SerializedName("screenshot_data") val screenshotData: String? = null
)

data class ReportIncidentResponse(
    val success: Boolean = false,
    @SerializedName("report_id") val reportId: Int = 0,
    val message: String? = null,
    val error: String? = null
)

data class SubscribeRequest(
    val type: String,
    val endpoint: String
)

data class SubscribeResponse(
    val success: Boolean = false,
    val verified: Boolean = false,
    @SerializedName("email_sent") val emailSent: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    @SerializedName("verification_url") val verificationUrl: String? = null
)

data class AiChatHistoryEntry(
    val role: String,
    val text: String
)

data class AgentToolTraceDto(
    val tool: String = "",
    val label: String = "",
    val status: String = "ok",
    val summary: String = ""
)

data class AgentConfirmationDto(
    val title: String = "",
    val summary: String = "",
    val tool: String = "",
    val args: Map<String, Any?> = emptyMap(),
    @SerializedName("expires_at") val expiresAt: Long = 0L,
    val token: String = ""
)

data class AgentActionDto(
    val label: String = "",
    val action: String = "",
    val question: String? = null
)

data class AiChatRequest(
    val message: String? = null,
    val history: List<AiChatHistoryEntry> = emptyList(),
    @SerializedName("confirm_action") val confirmAction: AgentConfirmationDto? = null
)

data class AiChatResponse(
    val success: Boolean = false,
    val message: String = "",
    val error: String? = null,
    @SerializedName("agent_mode") val agentMode: Boolean = true,
    @SerializedName("user_role") val userRole: String = "student",
    @SerializedName("tool_traces") val toolTraces: List<AgentToolTraceDto> = emptyList(),
    @SerializedName("pending_confirmation") val pendingConfirmation: AgentConfirmationDto? = null,
    @SerializedName("refresh_ui") val refreshUi: Boolean = false,
    val actions: List<AgentActionDto> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val timestamp: String = ""
)

data class FifoSummaryDto(
    val total: Int = 0,
    val pending: Int = 0,
    @SerializedName("in_progress") val inProgress: Int = 0,
    val resolved: Int = 0
)

data class FifoReportDto(
    val id: Int = 0,
    @SerializedName("fifo_rank") val fifoRank: String = "-",
    @SerializedName("is_unresolved") val isUnresolved: Boolean = true,
    @SerializedName("student_code") val studentCode: String = "",
    @SerializedName("reporter_name") val reporterName: String = "",
    @SerializedName("reporter_email") val reporterEmail: String = "",
    @SerializedName("service_id") val serviceId: Int? = null,
    @SerializedName("service_name") val serviceName: String = "",
    val location: String = "",
    val title: String = "",
    val description: String = "",
    @SerializedName("screenshot_data") val screenshotData: String? = null,
    @SerializedName("has_screenshot") val hasScreenshot: Boolean = false,
    val severity: String = "medium",
    @SerializedName("severity_label") val severityLabel: String = "",
    val status: String = "pending",
    @SerializedName("status_label") val statusLabel: String = "",
    @SerializedName("admin_note") val adminNote: String = "",
    @SerializedName("formatted_time") val formattedTime: String = "",
    @SerializedName("wait_time_text") val waitTimeText: String = ""
)

data class FifoQueueResponse(
    val success: Boolean = false,
    val summary: FifoSummaryDto = FifoSummaryDto(),
    val incidents: List<FifoReportDto> = emptyList(),
    val error: String? = null
)

data class AdminMetricsDto(
    @SerializedName("total_services") val totalServices: Int = 0,
    @SerializedName("operational_count") val operationalCount: Int = 0,
    @SerializedName("outage_count") val outageCount: Int = 0,
    @SerializedName("degraded_count") val degradedCount: Int = 0,
    @SerializedName("maintenance_services_count") val maintenanceServicesCount: Int = 0,
    @SerializedName("effective_active_incidents") val effectiveActiveIncidents: Int = 0,
    @SerializedName("avg_uptime_90d") val avgUptime90d: Double = 100.0,
    @SerializedName("fifo_pending_count") val fifoPendingCount: Int = 0,
    @SerializedName("users_count") val usersCount: Int = 0,
    @SerializedName("verified_subs_count") val verifiedSubsCount: Int = 0
)

data class AdminDashboardResponse(
    val success: Boolean = false,
    val metrics: AdminMetricsDto = AdminMetricsDto(),
    @SerializedName("maintenance_lock") val maintenanceLock: MaintenanceLockDto = MaintenanceLockDto(),
    val services: List<ServiceDto> = emptyList(),
    val incidents: List<IncidentDto> = emptyList(),
    val maintenances: List<MaintenanceDto> = emptyList(),
    val error: String? = null
)

data class MyReportCountsDto(
    val total: Int = 0,
    val pending: Int = 0,
    @SerializedName("in_progress") val inProgress: Int = 0,
    val resolved: Int = 0,
    val rejected: Int = 0
)

data class MyReportDto(
    val id: Int = 0,
    @SerializedName("fifo_rank") val fifoRank: String = "-",
    @SerializedName("is_unresolved") val isUnresolved: Boolean = true,
    @SerializedName("student_code") val studentCode: String = "",
    @SerializedName("reporter_name") val reporterName: String = "",
    @SerializedName("reporter_email") val reporterEmail: String = "",
    @SerializedName("service_id") val serviceId: Int? = null,
    @SerializedName("service_name") val serviceName: String = "Hệ thống chung",
    val location: String = "",
    val title: String = "",
    val description: String = "",
    @SerializedName("screenshot_data") val screenshotData: String? = null,
    @SerializedName("has_screenshot") val hasScreenshot: Boolean = false,
    val severity: String = "medium",
    @SerializedName("severity_label") val severityLabel: String = "",
    val status: String = "pending",
    @SerializedName("status_label") val statusLabel: String = "",
    @SerializedName("admin_note") val adminNote: String = "",
    @SerializedName("created_at") val createdAt: String = "",
    @SerializedName("created_at_fmt") val createdAtFmt: String = ""
)

data class MyReportsResponse(
    val success: Boolean = false,
    val counts: MyReportCountsDto = MyReportCountsDto(),
    val reports: List<MyReportDto> = emptyList(),
    val error: String? = null
)

data class ItAnnouncementDto(
    val id: Int = 0,
    @SerializedName("source_channel") val sourceChannel: String = "",
    @SerializedName("source_name") val sourceName: String = "Bộ phận CNTT UTH",
    val category: String = "notice",
    @SerializedName("category_label") val categoryLabel: String = "Thông báo CNTT",
    val priority: String = "normal",
    @SerializedName("priority_label") val priorityLabel: String = "Bình thường",
    val level: String = "info",
    @SerializedName("service_name") val serviceName: String = "Hệ thống chung",
    val title: String = "",
    val content: String = "",
    @SerializedName("created_at") val createdAt: String = "",
    @SerializedName("created_at_fmt") val createdAtFmt: String = ""
)

data class ItChannelResponse(
    val success: Boolean = false,
    val announcements: List<ItAnnouncementDto> = emptyList(),
    val error: String? = null
)
