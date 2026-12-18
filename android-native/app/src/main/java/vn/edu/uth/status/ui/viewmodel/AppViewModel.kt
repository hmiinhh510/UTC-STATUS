package vn.edu.uth.status.ui.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.edu.uth.status.data.api.ApiClient
import vn.edu.uth.status.data.local.SessionManager
import vn.edu.uth.status.data.model.*
import java.io.ByteArrayOutputStream

data class ChatBubble(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val timestamp: String = "",
    val toolTraces: List<AgentToolTraceDto> = emptyList(),
    val pendingConfirmation: AgentConfirmationDto? = null,
    val confirmationStatus: String? = null, // null | "confirmed" | "cancelled"
    val actions: List<AgentActionDto> = emptyList()
)

data class OtpPendingState(
    val challengeId: Int = 0,
    val email: String = "",
    val maskedEmail: String = "",
    val infoMessage: String = ""
)

data class AppUiState(
    val isBootstrapping: Boolean = true,
    val isBusy: Boolean = false,
    val isDarkMode: Boolean = false,
    val currentUser: UserDto? = null,
    val maintenanceLock: MaintenanceLockDto? = null,
    val bypassMaintenanceForAdminLogin: Boolean = false,
    val publicInfo: PublicInfoResponse? = null,

    val errorMessage: String? = null,
    val successMessage: String? = null,

    // Auth OTP states
    val registerOtpPending: OtpPendingState? = null,
    val forgotOtpPending: OtpPendingState? = null,

    // Saved credentials (Remember password)
    val rememberCredentials: Boolean = false,
    val savedAccount: String = "",
    val savedPassword: String = "",

    // Student state
    val studentStatus: StatusResponse? = null,
    val selectedServiceUptime: UptimeResponse? = null,
    val isUptimeLoading: Boolean = false,
    val maintenancesList: MaintenancesResponse? = null,
    val incidentsList: List<IncidentDto> = emptyList(),
    val myReports: List<MyReportDto> = emptyList(),
    val isMyReportsLoading: Boolean = false,
    val itAnnouncements: List<ItAnnouncementDto> = emptyList(),
    val lastReportId: Int? = null,
    val subscribeResult: SubscribeResponse? = null,
    val chatMessages: List<ChatBubble> = initialAgentBubbles("student"),
    val chatSuggestions: List<String> = initialAgentSuggestions("student"),
    val isChatLoading: Boolean = false,

    // Admin state
    val adminDashboard: AdminDashboardResponse? = null,
    val fifoQueue: FifoQueueResponse? = null
)

private fun initialAgentBubbles(role: String): List<ChatBubble> = listOf(
    ChatBubble(
        isUser = false,
        text = if (role == "admin") {
            "Xin chào Quản trị viên! Tôi là UTH AI Agent — có thể xem hàng đợi FIFO, tổng hợp hệ thống, đổi trạng thái dịch vụ, xử lý báo cáo FIFO hoặc bật/tắt khóa bảo trì (kèm bước xác nhận an toàn)."
        } else {
            "Xin chào! Tôi là UTH AI Agent — có thể trực tiếp tạo báo cáo sự cố FIFO (vd: \"Báo lỗi Wifi eduroam mất mạng ở Phòng A7.204\"), tra cứu báo cáo bạn đã gửi, đăng ký nhận thông báo và kiểm tra dịch vụ."
        }
    )
)

private fun initialAgentSuggestions(role: String): List<String> = if (role == "admin") {
    listOf(
        "Xem hàng đợi FIFO chờ xử lý",
        "Báo cáo tổng quan hệ thống hôm nay",
        "Chuyển dịch vụ Thư viện số sang bảo trì",
        "Bật khóa bảo trì tổng"
    )
} else {
    listOf(
        "Báo lỗi Wifi eduroam mất mạng ở Phòng A7.204",
        "Kiểm tra báo cáo của tôi",
        "Đăng ký nhận thông báo qua email cho tôi",
        "Cổng đăng ký tín chỉ có ổn định không?"
    )
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionManager = SessionManager(application)
    private val api = ApiClient.create(sessionManager)

    private val _uiState = MutableStateFlow(
        AppUiState(
            isDarkMode = sessionManager.isDarkMode(),
            currentUser = sessionManager.getUser(),
            rememberCredentials = sessionManager.isRememberCredentialsEnabled(),
            savedAccount = sessionManager.getSavedAccount(),
            savedPassword = sessionManager.getSavedPassword()
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        bootstrap()
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    fun clearSavedCredentials() {
        sessionManager.clearRememberedCredentials()
        _uiState.update {
            it.copy(
                rememberCredentials = false,
                savedAccount = "",
                savedPassword = "",
                successMessage = "Đã xóa thông tin đăng nhập đã lưu."
            )
        }
    }

    fun toggleDarkMode() {
        val next = !_uiState.value.isDarkMode
        sessionManager.setDarkMode(next)
        _uiState.update { it.copy(isDarkMode = next) }
    }

    fun enterAdminLoginDuringLock() {
        _uiState.update {
            it.copy(
                bypassMaintenanceForAdminLogin = true,
                errorMessage = null,
                successMessage = null
            )
        }
    }

    fun bootstrap() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBootstrapping = true, errorMessage = null) }
            try {
                val pubRes = api.getPublicInfo()
                val pubBody = if (pubRes.isSuccessful) pubRes.body() else null
                val lock = pubBody?.maintenanceLock

                val savedToken = sessionManager.getToken()
                if (!savedToken.isNullOrBlank()) {
                    val meRes = api.getMe()
                    if (meRes.isSuccessful && meRes.body()?.user != null) {
                        val user = meRes.body()!!.user!!
                        sessionManager.saveSession(savedToken, user)
                        _uiState.update {
                            it.copy(
                                isBootstrapping = false,
                                currentUser = user,
                                publicInfo = pubBody,
                                maintenanceLock = if (lock?.locked == true && user.role != "admin") lock else null,
                                bypassMaintenanceForAdminLogin = false,
                                chatMessages = initialAgentBubbles(user.role),
                                chatSuggestions = initialAgentSuggestions(user.role)
                            )
                        }
                        if (user.role == "admin") {
                            loadAdminDashboard()
                            loadFifoQueue()
                        } else if (lock?.locked != true) {
                            loadStudentDashboard()
                            loadMaintenancesAndIncidents()
                            loadMyReports()
                            loadItAnnouncements()
                        }
                        return@launch
                    } else {
                        val err = ApiClient.parseError(meRes)
                        if (err.code == 503 && err.maintenanceLock != null) {
                            _uiState.update {
                                it.copy(
                                    isBootstrapping = false,
                                    publicInfo = pubBody,
                                    maintenanceLock = err.maintenanceLock,
                                    bypassMaintenanceForAdminLogin = false
                                )
                            }
                            return@launch
                        }
                        sessionManager.clearSession()
                    }
                }

                _uiState.update {
                    it.copy(
                        isBootstrapping = false,
                        currentUser = null,
                        publicInfo = pubBody,
                        maintenanceLock = if (lock?.locked == true) lock else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBootstrapping = false,
                        errorMessage = "Không thể kết nối máy chủ: ${e.localizedMessage ?: "Lỗi mạng"}"
                    )
                }
            }
        }
    }

    fun login(account: String, password: String, rememberCredentials: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val cleanAccount = account.trim()
                val res = api.login(
                    mapOf(
                        "action" to "login",
                        "account" to cleanAccount,
                        "password" to password,
                        "device_name" to "UTH Android Native"
                    )
                )
                if (res.isSuccessful && res.body()?.success == true && res.body()?.token != null && res.body()?.user != null) {
                    val body = res.body()!!
                    val user = body.user!!
                    sessionManager.saveSession(body.token!!, user)
                    if (rememberCredentials) {
                        sessionManager.saveRememberedCredentials(cleanAccount, password)
                    } else {
                        sessionManager.clearRememberedCredentials()
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            currentUser = user,
                            rememberCredentials = rememberCredentials,
                            savedAccount = if (rememberCredentials) cleanAccount else "",
                            savedPassword = if (rememberCredentials) password else "",
                            maintenanceLock = null,
                            bypassMaintenanceForAdminLogin = false,
                            successMessage = body.message,
                            chatMessages = initialAgentBubbles(user.role),
                            chatSuggestions = initialAgentSuggestions(user.role)
                        )
                    }
                    if (user.role == "admin") {
                        loadAdminDashboard()
                        loadFifoQueue()
                    } else {
                        loadStudentDashboard()
                        loadMaintenancesAndIncidents()
                        loadMyReports()
                        loadItAnnouncements()
                    }
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = err.message,
                            maintenanceLock = err.maintenanceLock ?: it.maintenanceLock,
                            bypassMaintenanceForAdminLogin = if (err.code == 503) false else it.bypassMaintenanceForAdminLogin
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi kết nối: ${e.localizedMessage}") }
            }
        }
    }

    fun requestRegisterOtp(fullName: String, username: String, email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.requestOtp(
                    mapOf(
                        "action" to "register_request_otp",
                        "full_name" to fullName.trim(),
                        "username" to username.trim(),
                        "email" to email.trim(),
                        "password" to password
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            registerOtpPending = OtpPendingState(
                                challengeId = body.challengeId,
                                email = body.email,
                                maskedEmail = body.maskedEmail,
                                infoMessage = body.message ?: "Đã gửi mã OTP"
                            ),
                            successMessage = body.message
                        )
                    }
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi kết nối: ${e.localizedMessage}") }
            }
        }
    }

    fun verifyRegisterOtp(otp: String) {
        val pending = _uiState.value.registerOtpPending ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.verifyRegisterOtp(
                    mapOf(
                        "action" to "register_verify_otp",
                        "challenge_id" to pending.challengeId,
                        "email" to pending.email,
                        "otp" to otp.trim(),
                        "device_name" to "UTH Android Native"
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true && body.token != null && body.user != null) {
                    sessionManager.saveSession(body.token, body.user)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            currentUser = body.user,
                            registerOtpPending = null,
                            successMessage = body.message
                        )
                    }
                    loadStudentDashboard()
                    loadMaintenancesAndIncidents()
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi kết nối: ${e.localizedMessage}") }
            }
        }
    }

    fun cancelRegisterOtp() {
        _uiState.update { it.copy(registerOtpPending = null, errorMessage = null) }
    }

    fun requestForgotOtp(account: String, email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.requestOtp(
                    mapOf(
                        "action" to "forgot_request_otp",
                        "account" to account.trim(),
                        "email" to email.trim()
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            forgotOtpPending = OtpPendingState(
                                challengeId = body.challengeId,
                                email = body.email,
                                maskedEmail = body.maskedEmail,
                                infoMessage = body.message ?: "Đã gửi mã OTP"
                            ),
                            successMessage = body.message
                        )
                    }
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi kết nối: ${e.localizedMessage}") }
            }
        }
    }

    fun verifyForgotOtp(otp: String, newPassword: String, onResetComplete: () -> Unit) {
        val pending = _uiState.value.forgotOtpPending ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.simpleAuthAction(
                    mapOf(
                        "action" to "forgot_verify_otp",
                        "challenge_id" to pending.challengeId,
                        "email" to pending.email,
                        "otp" to otp.trim(),
                        "new_password" to newPassword
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            forgotOtpPending = null,
                            successMessage = body.message ?: "Đặt lại mật khẩu thành công!"
                        )
                    }
                    onResetComplete()
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi kết nối: ${e.localizedMessage}") }
            }
        }
    }

    fun cancelForgotOtp() {
        _uiState.update { it.copy(forgotOtpPending = null, errorMessage = null) }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                api.simpleAuthAction(mapOf("action" to "logout"))
            } catch (_: Exception) {
            }
            sessionManager.clearSession()
            _uiState.update {
                it.copy(
                    currentUser = null,
                    studentStatus = null,
                    adminDashboard = null,
                    fifoQueue = null,
                    myReports = emptyList(),
                    registerOtpPending = null,
                    forgotOtpPending = null,
                    successMessage = "Đã đăng xuất."
                )
            }
            bootstrap()
        }
    }

    fun loadStudentDashboard() {
        viewModelScope.launch {
            try {
                val res = api.getStatus()
                if (res.isSuccessful && res.body() != null) {
                    _uiState.update { it.copy(studentStatus = res.body()) }
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Không tải được trạng thái: ${e.localizedMessage}") }
            }
        }
    }

    fun loadServiceUptime(serviceId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUptimeLoading = true, selectedServiceUptime = null) }
            try {
                val res = api.getServiceUptime(serviceId)
                if (res.isSuccessful && res.body() != null) {
                    _uiState.update { it.copy(isUptimeLoading = false, selectedServiceUptime = res.body()) }
                } else {
                    _uiState.update { it.copy(isUptimeLoading = false) }
                    handleProtectedApiError(res)
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isUptimeLoading = false) }
            }
        }
    }

    fun clearSelectedServiceUptime() {
        _uiState.update { it.copy(selectedServiceUptime = null) }
    }

    fun loadMaintenancesAndIncidents() {
        viewModelScope.launch {
            try {
                val mRes = api.getMaintenances("all")
                val iRes = api.getIncidents(1, 30)
                _uiState.update {
                    it.copy(
                        maintenancesList = if (mRes.isSuccessful) mRes.body() else it.maintenancesList,
                        incidentsList = if (iRes.isSuccessful) iRes.body()?.incidents.orEmpty() else it.incidentsList
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    fun submitIncidentReport(
        reporterName: String,
        studentCode: String,
        reporterEmail: String,
        serviceId: Int?,
        location: String,
        severity: String,
        title: String,
        description: String,
        screenshotDataUri: String?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null, lastReportId = null) }
            try {
                val res = api.reportIncident(
                    ReportIncidentRequest(
                        reporterName = reporterName.trim(),
                        studentCode = studentCode.trim(),
                        reporterEmail = reporterEmail.trim(),
                        location = location.trim(),
                        title = title.trim(),
                        description = description.trim(),
                        serviceId = serviceId,
                        severity = severity,
                        screenshotData = screenshotDataUri
                    )
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            lastReportId = body.reportId,
                            successMessage = body.message ?: "Đã gửi báo cáo sự cố #${body.reportId}"
                        )
                    }
                    loadMyReports()
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi gửi báo cáo: ${e.localizedMessage}") }
            }
        }
    }

    fun subscribeNotification(type: String, endpoint: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null, subscribeResult = null) }
            try {
                val res = api.subscribe(SubscribeRequest(type = type, endpoint = endpoint.trim()))
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            subscribeResult = body,
                            successMessage = body.message
                        )
                    }
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi đăng ký nhận tin: ${e.localizedMessage}") }
            }
        }
    }

    fun clearAgentChat() {
        val role = _uiState.value.currentUser?.role ?: "student"
        _uiState.update {
            it.copy(
                chatMessages = initialAgentBubbles(role),
                chatSuggestions = initialAgentSuggestions(role),
                isChatLoading = false
            )
        }
    }

    fun sendAiMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val history = _uiState.value.chatMessages.takeLast(6).map {
            AiChatHistoryEntry(role = if (it.isUser) "user" else "model", text = it.text)
        }
        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + ChatBubble(isUser = true, text = clean),
                isChatLoading = true
            )
        }
        viewModelScope.launch {
            try {
                val res = api.sendAiChat(AiChatRequest(message = clean, history = history))
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            chatMessages = it.chatMessages + ChatBubble(
                                isUser = false,
                                text = body.message,
                                timestamp = body.timestamp,
                                toolTraces = body.toolTraces,
                                pendingConfirmation = body.pendingConfirmation,
                                actions = body.actions
                            ),
                            chatSuggestions = body.suggestions.ifEmpty { it.chatSuggestions }
                        )
                    }
                    if (body.refreshUi) {
                        refreshDashboardForCurrentRole()
                    }
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            chatMessages = it.chatMessages + ChatBubble(isUser = false, text = err.message)
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isChatLoading = false,
                        chatMessages = it.chatMessages + ChatBubble(isUser = false, text = "Không thể kết nối AI Agent: ${e.localizedMessage}")
                    )
                }
            }
        }
    }

    fun confirmAgentAction(bubbleId: Long, confirmation: AgentConfirmationDto) {
        _uiState.update { state ->
            state.copy(
                isChatLoading = true,
                chatMessages = state.chatMessages.map {
                    if (it.id == bubbleId) it.copy(confirmationStatus = "confirmed") else it
                }
            )
        }
        viewModelScope.launch {
            try {
                val res = api.sendAiChat(AiChatRequest(confirmAction = confirmation))
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            chatMessages = it.chatMessages + ChatBubble(
                                isUser = false,
                                text = body.message,
                                timestamp = body.timestamp,
                                toolTraces = body.toolTraces,
                                actions = body.actions
                            ),
                            chatSuggestions = body.suggestions.ifEmpty { it.chatSuggestions }
                        )
                    }
                    if (body.refreshUi) {
                        refreshDashboardForCurrentRole()
                    }
                } else {
                    val err = ApiClient.parseError(res)
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            chatMessages = it.chatMessages + ChatBubble(isUser = false, text = err.message)
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isChatLoading = false,
                        chatMessages = it.chatMessages + ChatBubble(isUser = false, text = "Lỗi xác nhận thao tác: ${e.localizedMessage}")
                    )
                }
            }
        }
    }

    fun cancelAgentAction(bubbleId: Long) {
        _uiState.update { state ->
            state.copy(
                chatMessages = state.chatMessages.map {
                    if (it.id == bubbleId) it.copy(confirmationStatus = "cancelled") else it
                }
            )
        }
    }

    private fun refreshDashboardForCurrentRole() {
        val role = _uiState.value.currentUser?.role
        if (role == "admin") {
            loadAdminDashboard()
            loadFifoQueue()
        } else {
            loadStudentDashboard()
            loadMaintenancesAndIncidents()
            loadMyReports()
            loadItAnnouncements()
        }
    }

    fun loadItAnnouncements() {
        viewModelScope.launch {
            try {
                val res = api.getItAnnouncements()
                if (res.isSuccessful && res.body()?.success == true) {
                    _uiState.update { it.copy(itAnnouncements = res.body()?.announcements.orEmpty()) }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun loadMyReports() {
        viewModelScope.launch {
            _uiState.update { it.copy(isMyReportsLoading = true) }
            try {
                val res = api.getMyReports()
                if (res.isSuccessful && res.body()?.success == true) {
                    _uiState.update {
                        it.copy(
                            isMyReportsLoading = false,
                            myReports = res.body()?.reports.orEmpty()
                        )
                    }
                } else {
                    _uiState.update { it.copy(isMyReportsLoading = false) }
                    if (res.code() == 401 || res.code() == 503) {
                        handleProtectedApiError(res)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isMyReportsLoading = false) }
            }
        }
    }

    fun loadAdminDashboard() {
        viewModelScope.launch {
            try {
                val res = api.getAdminDashboard()
                if (res.isSuccessful && res.body()?.success == true) {
                    _uiState.update { it.copy(adminDashboard = res.body()) }
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Không tải được dashboard Admin: ${e.localizedMessage}") }
            }
        }
    }

    fun loadFifoQueue(status: String = "all") {
        viewModelScope.launch {
            try {
                val res = api.getFifoQueue(status)
                if (res.isSuccessful && res.body()?.success == true) {
                    _uiState.update { it.copy(fifoQueue = res.body()) }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun updateServiceStatus(serviceId: Int, status: String) {
        postAdmin(
            mapOf("action" to "update_service_status", "service_id" to serviceId, "status" to status)
        ) { loadAdminDashboard() }
    }

    fun toggleMasterLock(locked: Boolean) {
        postAdmin(
            mapOf("action" to "toggle_master_lock", "locked" to locked)
        ) { loadAdminDashboard() }
    }

    fun createIncident(title: String, severity: String, status: String, message: String, serviceId: Int?) {
        val payload = mutableMapOf<String, Any>(
            "action" to "create_incident",
            "title" to title.trim(),
            "severity" to severity,
            "status" to status,
            "message" to message.trim()
        )
        if (serviceId != null) {
            payload["service_ids"] = listOf(serviceId)
        }
        postAdmin(payload) { loadAdminDashboard() }
    }

    fun updateIncidentStatus(incidentId: String, status: String, message: String) {
        val intId = incidentId.toIntOrNull() ?: return
        postAdmin(
            mapOf(
                "action" to "update_incident",
                "incident_id" to intId,
                "status" to status,
                "message" to message.trim()
            )
        ) { loadAdminDashboard() }
    }

    fun createMaintenance(title: String, description: String, status: String, serviceId: Int?) {
        val payload = mutableMapOf<String, Any>(
            "action" to "create_maintenance",
            "title" to title.trim(),
            "description" to description.trim(),
            "status" to status
        )
        if (serviceId != null) {
            payload["service_ids"] = listOf(serviceId)
        }
        postAdmin(payload) { loadAdminDashboard() }
    }

    fun updateMaintenanceStatus(maintId: String, status: String) {
        val intId = maintId.toIntOrNull() ?: return
        postAdmin(
            mapOf("action" to "update_maintenance_status", "maintenance_id" to intId, "status" to status)
        ) { loadAdminDashboard() }
    }

    fun updateFifoStatus(reportId: Int, status: String, adminNote: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.updateFifoStatus(
                    mapOf("report_id" to reportId, "status" to status, "admin_note" to adminNote.trim())
                )
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update { it.copy(isBusy = false, successMessage = body.message) }
                    loadFifoQueue()
                    loadAdminDashboard()
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi cập nhật FIFO: ${e.localizedMessage}") }
            }
        }
    }

    fun deleteFifoReport(reportId: Int) {
        postAdmin(mapOf("action" to "delete_fifo_report", "report_id" to reportId)) {
            loadFifoQueue()
            loadAdminDashboard()
        }
    }

    private fun postAdmin(bodyMap: Map<String, Any>, onSuccessRefresh: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            try {
                val res = api.postAdminAction(bodyMap)
                val body = res.body()
                if (res.isSuccessful && body?.success == true) {
                    _uiState.update { it.copy(isBusy = false, successMessage = body.message) }
                    onSuccessRefresh()
                } else {
                    handleProtectedApiError(res)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Lỗi máy chủ: ${e.localizedMessage}") }
            }
        }
    }

    private fun handleProtectedApiError(res: retrofit2.Response<*>) {
        val err = ApiClient.parseError(res)
        if (err.code == 401) {
            sessionManager.clearSession()
            _uiState.update { it.copy(isBusy = false, currentUser = null, errorMessage = err.message) }
        } else if (err.code == 503 && err.maintenanceLock != null) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    maintenanceLock = err.maintenanceLock,
                    bypassMaintenanceForAdminLogin = false,
                    errorMessage = err.message
                )
            }
        } else {
            _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
        }
    }

    suspend fun encodeUriToDataUrl(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val rawBitmap = stream.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
            val maxDim = 800
            val scale = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height, 1f)
            val resized = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    rawBitmap,
                    (rawBitmap.width * scale).toInt().coerceAtLeast(1),
                    (rawBitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                rawBitmap
            }
            val out = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, 78, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } catch (_: Exception) {
            null
        }
    }
}
