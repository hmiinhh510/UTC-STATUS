package vn.edu.uth.status.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.edu.uth.status.R
import vn.edu.uth.status.data.model.ItAnnouncementDto
import vn.edu.uth.status.data.model.MyReportDto
import vn.edu.uth.status.data.model.ServiceDto
import vn.edu.uth.status.data.model.StatusResponse
import vn.edu.uth.status.data.model.UptimeDayDto
import vn.edu.uth.status.data.model.UptimeResponse
import vn.edu.uth.status.ui.theme.StatusGreen
import vn.edu.uth.status.ui.theme.statusColor
import vn.edu.uth.status.ui.theme.statusVietnameseLabel
import vn.edu.uth.status.ui.viewmodel.AppUiState
import vn.edu.uth.status.ui.viewmodel.AppViewModel

enum class StudentTab(val label: String) {
    STATUS("Trạng thái"),
    MAINTENANCE("Bảo trì"),
    REPORT("Báo sự cố"),
    SUBSCRIBE("Thông báo"),
    AI_CHAT("AI Agent")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentHomeScreen(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    var selectedTab by remember { mutableStateOf(StudentTab.STATUS) }
    var maintenanceSubTab by remember { mutableStateOf(0) } // 0 = Sắp tới, 1 = Hoàn tất, 2 = Sự cố
    var searchQuery by remember { mutableStateOf("") }
    var showDetailSheet by remember { mutableStateOf(false) }
    var showServicesKpiSheet by remember { mutableStateOf(false) }
    var showUptimeKpiSheet by remember { mutableStateOf(false) }

    val user = uiState.currentUser
    val statusData = uiState.studentStatus

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.uth_mark),
                            contentDescription = "UTH",
                            modifier = Modifier.height(24.dp),
                            contentScale = ContentScale.Fit
                        )
                        Column {
                            Text("UTH STATUS", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            if (user != null) {
                                Text(
                                    "SV: ${user.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleDarkMode() }) {
                        Icon(
                            if (uiState.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Đổi giao diện Sáng/Tối"
                        )
                    }
                    IconButton(onClick = {
                        viewModel.loadStudentDashboard()
                        viewModel.loadMaintenancesAndIncidents()
                        viewModel.loadItAnnouncements()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                    IconButton(onClick = { viewModel.logout() }) {
                        Icon(Icons.Default.Logout, contentDescription = "Đăng xuất")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                StudentTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        StudentTab.STATUS -> Icons.Default.ShowChart
                        StudentTab.MAINTENANCE -> Icons.Default.Build
                        StudentTab.REPORT -> Icons.Default.ReportProblem
                        StudentTab.SUBSCRIBE -> Icons.Default.Notifications
                        StudentTab.AI_CHAT -> Icons.Default.SmartToy
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            if (tab == StudentTab.MAINTENANCE) {
                                viewModel.loadMaintenancesAndIncidents()
                            } else if (tab == StudentTab.REPORT) {
                                viewModel.loadMyReports()
                            } else if (tab == StudentTab.SUBSCRIBE) {
                                viewModel.loadItAnnouncements()
                            }
                        },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                StudentTab.STATUS -> {
                    StudentStatusTab(
                        uiState = uiState,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onDismissFeedback = { viewModel.clearFeedback() },
                        onServiceClick = { svc ->
                            viewModel.loadServiceUptime(svc.id)
                            showDetailSheet = true
                        },
                        onGoServicesOverview = { showServicesKpiSheet = true },
                        onGoUptimeOverview = { showUptimeKpiSheet = true },
                        onGoIncidents = {
                            maintenanceSubTab = 2
                            viewModel.loadMaintenancesAndIncidents()
                            selectedTab = StudentTab.MAINTENANCE
                        },
                        onGoMaintenance = {
                            maintenanceSubTab = 0
                            viewModel.loadMaintenancesAndIncidents()
                            selectedTab = StudentTab.MAINTENANCE
                        }
                    )
                }

                StudentTab.MAINTENANCE -> {
                    StudentMaintenanceTab(
                        uiState = uiState,
                        initialSubTab = maintenanceSubTab,
                        onSubTabChange = { maintenanceSubTab = it }
                    )
                }

                StudentTab.REPORT -> {
                    StudentReportTab(uiState = uiState, viewModel = viewModel)
                }

                StudentTab.SUBSCRIBE -> {
                    StudentSubscribeTab(uiState = uiState, viewModel = viewModel)
                }

                StudentTab.AI_CHAT -> {
                    AiAgentChatView(
                        uiState = uiState,
                        viewModel = viewModel,
                        onActionNavigate = { act ->
                            when (act) {
                                "openIncidentModal" -> selectedTab = StudentTab.REPORT
                                "openMaintenanceModal" -> selectedTab = StudentTab.MAINTENANCE
                            }
                        }
                    )
                }
            }

            if (showDetailSheet) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    sheetState = sheetState,
                    onDismissRequest = {
                        showDetailSheet = false
                        viewModel.clearSelectedServiceUptime()
                    }
                ) {
                    ServiceUptimeDetailSheet(
                        isLoading = uiState.isUptimeLoading,
                        uptime = uiState.selectedServiceUptime
                    )
                }
            }

            if (showServicesKpiSheet && statusData != null) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    sheetState = sheetState,
                    onDismissRequest = { showServicesKpiSheet = false }
                ) {
                    KpiServicesOverviewSheet(
                        statusData = statusData,
                        onServiceClick = { svc ->
                            showServicesKpiSheet = false
                            viewModel.loadServiceUptime(svc.id)
                            showDetailSheet = true
                        }
                    )
                }
            }

            if (showUptimeKpiSheet && statusData != null) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    sheetState = sheetState,
                    onDismissRequest = { showUptimeKpiSheet = false }
                ) {
                    KpiUptimeOverviewSheet(
                        statusData = statusData,
                        onServiceClick = { svc ->
                            showUptimeKpiSheet = false
                            viewModel.loadServiceUptime(svc.id)
                            showDetailSheet = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentStatusTab(
    uiState: AppUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onDismissFeedback: () -> Unit,
    onServiceClick: (ServiceDto) -> Unit,
    onGoServicesOverview: () -> Unit,
    onGoUptimeOverview: () -> Unit,
    onGoIncidents: () -> Unit,
    onGoMaintenance: () -> Unit
) {
    val statusData = uiState.studentStatus
    if (statusData == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val filteredServices = remember(statusData.services, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) statusData.services
        else statusData.services.filter {
            it.name.lowercase().contains(q) || (it.groupName ?: "").lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = true, message = uiState.errorMessage, onClose = onDismissFeedback) }
        }
        if (!uiState.successMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = false, message = uiState.successMessage, onClose = onDismissFeedback) }
        }

        // Overall status banner
        item {
            val overall = statusData.overall
            val c = statusColor(overall.status)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = c.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = c)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(overall.message.ifBlank { "Hệ thống hoạt động bình thường" }, fontWeight = FontWeight.Bold, color = c)
                        Text(
                            "Cập nhật lúc ${statusData.serverTime.ifBlank { "--:--" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2x2 KPI grid (all 4 cards clickable)
        item {
            val sum = statusData.summary
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Dịch vụ hoạt động",
                        value = "${sum.operationalCount}/${sum.totalServices}",
                        accent = StatusGreen,
                        modifier = Modifier.weight(1f),
                        onClick = onGoServicesOverview
                    )
                    KpiCard(
                        title = "Uptime 90 ngày",
                        value = "${sum.avgUptime90d}%",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = onGoUptimeOverview
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Sự cố đang xử lý",
                        value = "${sum.activeIncidentsCount}",
                        accent = statusColor("major_outage"),
                        modifier = Modifier.weight(1f),
                        onClick = onGoIncidents
                    )
                    KpiCard(
                        title = "Lịch bảo trì",
                        value = "${sum.upcomingMaintenancesCount}",
                        accent = statusColor("maintenance"),
                        modifier = Modifier.weight(1f),
                        onClick = onGoMaintenance
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Tìm kiếm dịch vụ CNTT...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredServices, key = { it.id }) { svc ->
            val badgeColor = statusColor(svc.status)
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().clickable { onServiceClick(svc) },
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(svc.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            if (!svc.groupName.isNullOrBlank()) {
                                Text(
                                    svc.groupName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(color = badgeColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = svc.statusLabel.ifBlank { statusVietnameseLabel(svc.status) },
                                color = badgeColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!svc.description.isNullOrBlank()) {
                        Text(
                            svc.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Độ ổn định 90 ngày: ${svc.uptime90d}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Xem chi tiết ->",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val cardModifier = if (onClick != null) modifier.clickable { onClick() } else modifier
    ElevatedCard(modifier = cardModifier, shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = accent)
                if (onClick != null) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Xem chi tiết $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun KpiServicesOverviewSheet(
    statusData: StatusResponse,
    onServiceClick: (ServiceDto) -> Unit
) {
    val sum = statusData.summary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Tổng Quan Dịch Vụ CNTT", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Hoạt động", "${sum.operationalCount}", StatusGreen, Modifier.weight(1f))
            KpiCard("Bảo trì", "${sum.maintenanceCount}", statusColor("maintenance"), Modifier.weight(1f))
            KpiCard("Sự cố/Chậm", "${sum.outageCount + sum.degradedCount}", statusColor("major_outage"), Modifier.weight(1f))
        }
        Text(
            "Chạm vào dịch vụ để xem chi tiết biểu đồ 90 ngày:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        statusData.services.forEach { svc ->
            val c = statusColor(svc.status)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onServiceClick(svc) },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(svc.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text(svc.groupName ?: "Hệ thống UTH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(color = c.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            svc.statusLabel.ifBlank { statusVietnameseLabel(svc.status) },
                            color = c,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun KpiUptimeOverviewSheet(
    statusData: StatusResponse,
    onServiceClick: (ServiceDto) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Độ Ổn Định Uptime 90 Ngày", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Uptime trung bình toàn hệ thống", style = MaterialTheme.typography.labelMedium)
                Text("${statusData.summary.avgUptime90d}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Text("Chuẩn cam kết SLA CNTT: ≥ 99.5%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        statusData.services.forEach { svc ->
            val pct = svc.uptime90d.coerceIn(0.0, 100.0)
            val barColor = if (pct >= 99.5) StatusGreen else if (pct >= 98.0) statusColor("maintenance") else statusColor("major_outage")
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onServiceClick(svc) },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(svc.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text("${pct}%", fontWeight = FontWeight.Bold, color = barColor, style = MaterialTheme.typography.bodyMedium)
                    }
                    LinearProgressIndicator(
                        progress = (pct / 100.0).toFloat(),
                        color = barColor,
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ServiceUptimeDetailSheet(
    isLoading: Boolean,
    uptime: UptimeResponse?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading) {
            Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        val svc = uptime?.service
        if (uptime == null || svc == null) {
            Text("Không tải được dữ liệu uptime.", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(24.dp))
            return
        }

        Text(svc.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (!svc.description.isNullOrBlank()) {
            Text(svc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Uptime 90 ngày", "${uptime.summary.avgUptimePct}%", StatusGreen, Modifier.weight(1f))
            KpiCard("Sự cố (90d)", "${uptime.summary.totalIncidents90d}", statusColor("major_outage"), Modifier.weight(1f))
            KpiCard("Downtime", "${uptime.summary.totalDowntimeMinutes}p", statusColor("maintenance"), Modifier.weight(1f))
        }

        Text("Biểu đồ ổn định 90 ngày (Native Canvas)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        UptimeCanvasBarChart(days = uptime.daily)

        if (uptime.incidents.isNotEmpty()) {
            Text("Sự cố gần đây", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            uptime.incidents.take(5).forEach { inc ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(inc.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${statusVietnameseLabel(inc.status)} • ${inc.startedAt}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun UptimeCanvasBarChart(days: List<UptimeDayDto>) {
    val items = days.takeLast(60)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        if (items.isEmpty()) return@Canvas
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (items.size - 1)) / items.size).coerceAtLeast(2f)
        items.forEachIndexed { idx, d ->
            val barColor = when {
                d.uptimePct >= 99.5 -> Color(0xFF16A34A)
                d.uptimePct >= 95.0 -> Color(0xFFF59E0B)
                else -> Color(0xFFDC2626)
            }
            val ratio = (d.uptimePct / 100.0).toFloat().coerceIn(0.2f, 1f)
            val barHeight = size.height * ratio
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

@Composable
private fun StudentMaintenanceTab(
    uiState: AppUiState,
    initialSubTab: Int = 0,
    onSubTabChange: (Int) -> Unit = {}
) {
    var mode by remember { mutableStateOf(initialSubTab) } // 0 = Sắp tới, 1 = Hoàn tất, 2 = Sự cố
    LaunchedEffect(initialSubTab) {
        mode = initialSubTab
    }
    val mData = uiState.maintenancesList

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TabRow(selectedTabIndex = mode) {
                Tab(selected = mode == 0, onClick = { mode = 0; onSubTabChange(0) }, text = { Text("Sắp tới") })
                Tab(selected = mode == 1, onClick = { mode = 1; onSubTabChange(1) }, text = { Text("Hoàn tất") })
                Tab(selected = mode == 2, onClick = { mode = 2; onSubTabChange(2) }, text = { Text("Sự cố") })
            }
        }

        if (mode == 2) {
            if (uiState.incidentsList.isEmpty()) {
                item { Text("Chưa có sự cố nào được ghi nhận.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(uiState.incidentsList, key = { it.id }) { inc ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(inc.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Surface(color = statusColor(inc.status).copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        statusVietnameseLabel(inc.status),
                                        color = statusColor(inc.status),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (!inc.affectedServices.isNullOrBlank()) {
                                Text("Dịch vụ: ${inc.affectedServices}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Bắt đầu: ${inc.startedAt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inc.updates.lastOrNull()?.let { upd ->
                                Text(upd.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        } else {
            val list = if (mode == 0) mData?.upcoming.orEmpty() else mData?.past.orEmpty()
            if (list.isEmpty()) {
                item { Text("Không có lịch bảo trì trong mục này.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(list, key = { it.id }) { m ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(m.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Surface(color = statusColor(m.status).copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        statusVietnameseLabel(m.status),
                                        color = statusColor(m.status),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (!m.affectedServices.isNullOrBlank()) {
                                Text("Ảnh hưởng: ${m.affectedServices}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (!m.description.isNullOrBlank()) {
                                Text(m.description, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "Bắt đầu: ${m.scheduledAt} • Kết thúc: ${m.expectedEnd}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentReportTab(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = uiState.currentUser
    val services = uiState.studentStatus?.services.orEmpty()
    var reportMode by remember { mutableStateOf(0) } // 0 = Gửi báo cáo, 1 = Đã báo cáo

    var reporterName by remember(user?.displayName) { mutableStateOf(user?.displayName ?: "") }
    var studentCode by remember(user?.username) { mutableStateOf(user?.username ?: "") }
    var reporterEmail by remember(user?.email) { mutableStateOf(user?.email ?: "") }
    var selectedService by remember(services) { mutableStateOf(services.firstOrNull()) }
    var serviceDropdownExpanded by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("medium") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var screenshotDataUri by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                screenshotDataUri = viewModel.encodeUriToDataUrl(context, uri)
            }
        }
    }

    val isWifiService = remember(selectedService) {
        val n = selectedService?.name?.lowercase().orEmpty()
        n.contains("wifi") || n.contains("wi-fi") || n.contains("eduroam")
    }

    LaunchedEffect(uiState.lastReportId) {
        if (uiState.lastReportId != null) {
            title = ""
            description = ""
            location = ""
            screenshotDataUri = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = reportMode) {
            Tab(
                selected = reportMode == 0,
                onClick = { reportMode = 0 },
                text = { Text("Gửi báo cáo", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = reportMode == 1,
                onClick = {
                    reportMode = 1
                    viewModel.loadMyReports()
                },
                text = { Text("Đã báo cáo (${uiState.myReports.size})", fontWeight = FontWeight.SemiBold) }
            )
        }

        if (reportMode == 1) {
            StudentMyReportsListSection(uiState = uiState, onRefresh = { viewModel.loadMyReports() })
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Gửi Báo Cáo Sự Cố (FIFO)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        if (!uiState.errorMessage.isNullOrBlank()) {
            FeedbackBanner(isError = true, message = uiState.errorMessage, onClose = { viewModel.clearFeedback() })
        }
        if (!uiState.successMessage.isNullOrBlank()) {
            FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() })
        }

        OutlinedTextField(value = reporterName, onValueChange = { reporterName = it }, label = { Text("Họ và tên *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = studentCode, onValueChange = { studentCode = it }, label = { Text("Mã SV") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = reporterEmail, onValueChange = { reporterEmail = it }, label = { Text("Email liên hệ *") }, modifier = Modifier.weight(1.3f), singleLine = true)
        }

        ExposedDropdownMenuBox(
            expanded = serviceDropdownExpanded,
            onExpandedChange = { serviceDropdownExpanded = it }
        ) {
            OutlinedTextField(
                value = selectedService?.name ?: "Hệ thống chung",
                onValueChange = {},
                readOnly = true,
                label = { Text("Dịch vụ bị ảnh hưởng") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceDropdownExpanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = serviceDropdownExpanded,
                onDismissRequest = { serviceDropdownExpanded = false }
            ) {
                services.forEach { svc ->
                    DropdownMenuItem(
                        text = { Text(svc.name) },
                        onClick = {
                            selectedService = svc
                            serviceDropdownExpanded = false
                        }
                    )
                }
            }
        }

        if (isWifiService) {
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Vị trí / Phòng học bị mất Wi-Fi *") },
                placeholder = { Text("Ví dụ: Thư viện Tầng 3, Phòng A7.204") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Text("Mức độ ảnh hưởng", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            listOf("low" to "Thấp", "medium" to "Trung bình", "high" to "Cao", "critical" to "Nghiêm trọng").forEach { (key, lbl) ->
                FilterChip(
                    selected = severity == key,
                    onClick = { severity = key },
                    label = { Text(lbl) }
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Tiêu đề sự cố tóm tắt *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Mô tả chi tiết hiện tượng *") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (screenshotDataUri == null) "Đính kèm ảnh lỗi" else "Đổi ảnh đính kèm")
            }
            if (screenshotDataUri != null) {
                Text("Đã chọn ảnh", color = StatusGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = { screenshotDataUri = null }) { Text("Xóa") }
            }
        }

        Button(
            onClick = {
                viewModel.submitIncidentReport(
                    reporterName = reporterName,
                    studentCode = studentCode,
                    reporterEmail = reporterEmail,
                    serviceId = selectedService?.id,
                    location = if (isWifiService) location else "",
                    severity = severity,
                    title = title,
                    description = description,
                    screenshotDataUri = screenshotDataUri
                )
            },
            enabled = !uiState.isBusy && reporterName.isNotBlank() && reporterEmail.isNotBlank() && title.isNotBlank() && description.isNotBlank() && (!isWifiService || location.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (uiState.isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Gửi báo cáo sự cố", fontWeight = FontWeight.Bold)
            }
        }
    }
    }
}

@Composable
private fun StudentMyReportsListSection(
    uiState: AppUiState,
    onRefresh: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Báo cáo sự cố đã gửi (${uiState.myReports.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Làm mới")
                }
            }
        }

        if (uiState.isMyReportsLoading && uiState.myReports.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (uiState.myReports.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "Bạn chưa gửi báo cáo sự cố nào. Hãy chuyển sang tab \"Gửi báo cáo\" nếu phát hiện dịch vụ gặp lỗi.",
                        modifier = Modifier.padding(18.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(uiState.myReports, key = { it.id }) { r ->
                MyReportCardItem(report = r)
            }
        }
    }
}

@Composable
private fun MyReportCardItem(report: MyReportDto) {
    val stColor = when (report.status) {
        "resolved" -> StatusGreen
        "rejected" -> MaterialTheme.colorScheme.outline
        "in_progress", "triaged", "confirmed" -> MaterialTheme.colorScheme.primary
        else -> statusColor("maintenance")
    }
    val bitmap = remember(report.screenshotData) {
        val raw = report.screenshotData ?: return@remember null
        val b64 = raw.substringAfter("base64,", raw)
        try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${report.id}", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    if (report.isUnresolved && report.fifoRank != "-") {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                "FIFO ${report.fifoRank}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(color = stColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            report.statusLabel.ifBlank { report.status },
                            color = stColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    report.createdAtFmt.ifBlank { report.createdAt },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(report.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(
                "${report.serviceName}${if (report.location.isNotBlank()) " • ${report.location}" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(report.description, style = MaterialTheme.typography.bodySmall)

            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Ảnh chụp báo cáo #${report.id}",
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    contentScale = ContentScale.Fit
                )
            }

            if (report.adminNote.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = StatusGreen.copy(alpha = 0.10f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Phản hồi từ Trung tâm CNTT:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = StatusGreen)
                        Text(report.adminNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentSubscribeTab(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    var channelType by remember { mutableStateOf("email") }
    var endpoint by remember(uiState.currentUser?.email) { mutableStateOf(uiState.currentUser?.email ?: "") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Thông Báo Từ Bộ Phận CNTT", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (uiState.itAnnouncements.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    "Hiện chưa có bản tin mới từ Bộ phận CNTT nhà trường.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            uiState.itAnnouncements.take(10).forEach { ann ->
                ItAnnouncementCardItem(ann)
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text("Đăng Ký Nhận Thông Báo Tự Động", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Nhận email hoặc tin nhắn Slack ngay khi có sự cố hoặc lịch bảo trì mới từ Trung tâm CNTT UTH.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!uiState.errorMessage.isNullOrBlank()) {
            FeedbackBanner(isError = true, message = uiState.errorMessage, onClose = { viewModel.clearFeedback() })
        }
        if (!uiState.successMessage.isNullOrBlank()) {
            FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(selected = channelType == "email", onClick = { channelType = "email" }, label = { Text("Email UTH / Gmail") })
            FilterChip(selected = channelType == "slack", onClick = { channelType = "slack"; endpoint = "" }, label = { Text("Slack Webhook") })
        }

        OutlinedTextField(
            value = endpoint,
            onValueChange = { endpoint = it },
            label = { Text(if (channelType == "email") "Địa chỉ Email nhận thông báo" else "URL Webhook Slack") },
            placeholder = { Text(if (channelType == "email") "annv0123@ut.edu.vn" else "https://hooks.slack.com/services/...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = { viewModel.subscribeNotification(channelType, endpoint) },
            enabled = !uiState.isBusy && endpoint.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Đăng ký nhận thông báo", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ItAnnouncementCardItem(ann: ItAnnouncementDto) {
    val accent = when (ann.level) {
        "danger" -> statusColor("major_outage")
        "warning" -> statusColor("maintenance")
        "success" -> StatusGreen
        else -> MaterialTheme.colorScheme.primary
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        ann.categoryLabel,
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    ann.createdAtFmt.ifBlank { ann.createdAt },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(ann.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(ann.content, style = MaterialTheme.typography.bodySmall)
            Text(
                "Nguồn: ${ann.sourceName} • ${ann.serviceName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
