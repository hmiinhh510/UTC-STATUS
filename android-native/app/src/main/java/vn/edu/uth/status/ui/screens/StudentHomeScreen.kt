package vn.edu.uth.status.ui.screens

import android.net.Uri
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.edu.uth.status.R
import vn.edu.uth.status.data.model.ServiceDto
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
    AI_CHAT("Trợ lý AI")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentHomeScreen(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    var selectedTab by remember { mutableStateOf(StudentTab.STATUS) }
    var searchQuery by remember { mutableStateOf("") }
    var showDetailSheet by remember { mutableStateOf(false) }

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
                        onGoMaintenance = { selectedTab = StudentTab.MAINTENANCE }
                    )
                }

                StudentTab.MAINTENANCE -> {
                    StudentMaintenanceTab(uiState = uiState)
                }

                StudentTab.REPORT -> {
                    StudentReportTab(uiState = uiState, viewModel = viewModel)
                }

                StudentTab.SUBSCRIBE -> {
                    StudentSubscribeTab(uiState = uiState, viewModel = viewModel)
                }

                StudentTab.AI_CHAT -> {
                    StudentAiChatTab(uiState = uiState, viewModel = viewModel)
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

        // 2x2 KPI grid
        item {
            val sum = statusData.summary
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Dịch vụ hoạt động",
                        value = "${sum.operationalCount}/${sum.totalServices}",
                        accent = StatusGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Uptime 90 ngày",
                        value = "${sum.avgUptime90d}%",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Sự cố đang xử lý",
                        value = "${sum.activeIncidentsCount}",
                        accent = statusColor("major_outage"),
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Lịch bảo trì",
                        value = "${sum.upcomingMaintenancesCount}",
                        accent = statusColor("maintenance"),
                        modifier = Modifier.weight(1f).clickable { onGoMaintenance() }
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
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier, shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
private fun StudentMaintenanceTab(uiState: AppUiState) {
    var mode by remember { mutableStateOf(0) } // 0 = Sắp tới, 1 = Hoàn tất, 2 = Sự cố
    val mData = uiState.maintenancesList

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TabRow(selectedTabIndex = mode) {
                Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Sắp tới") })
                Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text("Hoàn tất") })
                Tab(selected = mode == 2, onClick = { mode = 2 }, text = { Text("Sự cố") })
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
        Text("Đăng Ký Nhận Thông Báo Tự Động", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
private fun StudentAiChatTab(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    var inputText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.chatMessages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.text,
                                color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (msg.timestamp.isNotBlank()) {
                                Text(
                                    msg.timestamp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isChatLoading) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Trợ lý AI đang trả lời...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Quick Suggestion Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.chatSuggestions.forEach { chip ->
                SuggestionChip(
                    onClick = { viewModel.sendAiMessage(chip) },
                    label = { Text(chip, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Hỏi Trợ lý UTH STATUS...") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = {
                    val q = inputText
                    inputText = ""
                    viewModel.sendAiMessage(q)
                },
                enabled = inputText.isNotBlank() && !uiState.isChatLoading
            ) {
                Icon(Icons.Default.Send, contentDescription = "Gửi")
            }
        }
    }
}
