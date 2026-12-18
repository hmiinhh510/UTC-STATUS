package vn.edu.uth.status.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.uth.status.R
import vn.edu.uth.status.data.model.FifoReportDto
import vn.edu.uth.status.data.model.IncidentDto
import vn.edu.uth.status.data.model.MaintenanceDto
import vn.edu.uth.status.data.model.ServiceDto
import vn.edu.uth.status.ui.theme.StatusGreen
import vn.edu.uth.status.ui.theme.StatusRed
import vn.edu.uth.status.ui.theme.statusColor
import vn.edu.uth.status.ui.theme.statusVietnameseLabel
import vn.edu.uth.status.ui.viewmodel.AppUiState
import vn.edu.uth.status.ui.viewmodel.AppViewModel

enum class AdminTab(val label: String) {
    SERVICES("Dịch vụ"),
    INCIDENTS("Sự cố"),
    MAINTENANCE("Bảo trì"),
    FIFO("FIFO"),
    AI_AGENT("AI Agent")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeScreen(
    uiState: AppUiState,
    viewModel: AppViewModel
) {
    var selectedTab by remember { mutableStateOf(AdminTab.SERVICES) }
    var showLockDialog by remember { mutableStateOf(false) }

    val dash = uiState.adminDashboard
    val isLocked = dash?.maintenanceLock?.locked == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.uth_mark),
                            contentDescription = "UTH",
                            modifier = Modifier.height(22.dp),
                            contentScale = ContentScale.Fit
                        )
                        Text("Quản trị UTH", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = { showLockDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isLocked) StatusGreen else StatusRed
                        )
                    ) {
                        Icon(
                            if (isLocked) Icons.Default.CheckCircle else Icons.Default.Build,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isLocked) "Tắt bảo trì" else "Bảo trì", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { viewModel.toggleDarkMode() }) {
                        Icon(
                            if (uiState.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Theme"
                        )
                    }
                    IconButton(onClick = { viewModel.logout() }) {
                        Icon(Icons.Default.Logout, contentDescription = "Đăng xuất")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                AdminTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AdminTab.SERVICES -> Icons.Default.Dns
                        AdminTab.INCIDENTS -> Icons.Default.Warning
                        AdminTab.MAINTENANCE -> Icons.Default.Build
                        AdminTab.FIFO -> Icons.Default.FormatListNumbered
                        AdminTab.AI_AGENT -> Icons.Default.SmartToy
                    }
                    val badgeCount = if (tab == AdminTab.FIFO) (dash?.metrics?.fifoPendingCount ?: 0) else 0
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            when (tab) {
                                AdminTab.FIFO -> viewModel.loadFifoQueue()
                                AdminTab.AI_AGENT -> Unit
                                else -> viewModel.loadAdminDashboard()
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (badgeCount > 0) {
                                        Badge { Text("$badgeCount") }
                                    }
                                }
                            ) {
                                Icon(icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                AdminTab.SERVICES -> AdminServicesTab(uiState, viewModel)
                AdminTab.INCIDENTS -> AdminIncidentsTab(uiState, viewModel)
                AdminTab.MAINTENANCE -> AdminMaintenanceTab(uiState, viewModel)
                AdminTab.FIFO -> AdminFifoTab(uiState, viewModel)
                AdminTab.AI_AGENT -> AiAgentChatView(
                    uiState = uiState,
                    viewModel = viewModel,
                    onActionNavigate = { act ->
                        when (act) {
                            "openIncidentModal" -> selectedTab = AdminTab.FIFO
                            "openMaintenanceModal" -> selectedTab = AdminTab.MAINTENANCE
                        }
                    }
                )
            }
        }

        if (showLockDialog) {
            AlertDialog(
                onDismissRequest = { showLockDialog = false },
                title = { Text(if (isLocked) "Tắt chế độ bảo trì?" else "Bật chế độ bảo trì?") },
                text = {
                    Text(
                        if (isLocked) "Cổng Sinh viên và các API sẽ mở lại hoạt động bình thường."
                        else "Cổng Sinh viên sẽ hiển thị màn hình bảo trì (HTTP 503). Tài khoản Admin vẫn truy cập bình thường."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showLockDialog = false
                            viewModel.toggleMasterLock(!isLocked)
                        }
                    ) { Text(if (isLocked) "Xác nhận tắt bảo trì" else "Xác nhận bảo trì") }
                },
                dismissButton = {
                    TextButton(onClick = { showLockDialog = false }) { Text("Hủy") }
                }
            )
        }
    }
}

@Composable
private fun AdminServicesTab(uiState: AppUiState, viewModel: AppViewModel) {
    val dash = uiState.adminDashboard
    if (dash == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var serviceForStatus by remember { mutableStateOf<ServiceDto?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = true, message = uiState.errorMessage, onClose = { viewModel.clearFeedback() }) }
        }
        if (!uiState.successMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() }) }
        }

        item {
            val m = dash.metrics
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard("Dịch vụ hoạt động", "${m.operationalCount}/${m.totalServices}", StatusGreen, Modifier.weight(1f))
                    KpiCard("Sự cố công bố", "${m.effectiveActiveIncidents}", StatusRed, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard("Hàng đợi FIFO", "${m.fifoPendingCount}", statusColor("maintenance"), Modifier.weight(1f))
                    KpiCard("Uptime SLA 90d", "${m.avgUptime90d}%", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
            }
        }

        item {
            Text("Danh sách dịch vụ (Chạm để đổi trạng thái)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(dash.services, key = { it.id }) { svc ->
            val col = statusColor(svc.status)
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().clickable { serviceForStatus = svc },
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(svc.name, fontWeight = FontWeight.Bold)
                        Text(svc.groupName ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(color = col.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            statusVietnameseLabel(svc.status),
                            color = col,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }

    val target = serviceForStatus
    if (target != null) {
        AlertDialog(
            onDismissRequest = { serviceForStatus = null },
            title = { Text("Đổi trạng thái: ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("operational", "degraded", "partial_outage", "major_outage", "maintenance").forEach { st ->
                        OutlinedButton(
                            onClick = {
                                serviceForStatus = null
                                viewModel.updateServiceStatus(target.id, st)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(statusVietnameseLabel(st), color = statusColor(st), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { serviceForStatus = null }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun AdminIncidentsTab(uiState: AppUiState, viewModel: AppViewModel) {
    val dash = uiState.adminDashboard
    val incidents = dash?.incidents.orEmpty()
    var showCreate by remember { mutableStateOf(false) }
    var editingInc by remember { mutableStateOf<IncidentDto?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!uiState.successMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() }) }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Quản lý Sự cố (${incidents.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(onClick = { showCreate = true }) { Text("+ Công bố sự cố") }
            }
        }
        items(incidents, key = { it.id }) { inc ->
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().clickable { editingInc = inc },
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(inc.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(statusVietnameseLabel(inc.status), color = statusColor(inc.status), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    if (!inc.affectedServices.isNullOrBlank()) {
                        Text("Dịch vụ: ${inc.affectedServices}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (!inc.latestUpdate.isNullOrBlank()) {
                        Text(inc.latestUpdate, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf("") }
        var sev by remember { mutableStateOf("minor") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Công bố Sự cố mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tiêu đề sự cố") })
                    OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Nội dung cập nhật") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("minor", "major", "critical").forEach { s ->
                            FilterChip(selected = sev == s, onClick = { sev = s }, label = { Text(s) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreate = false
                        viewModel.createIncident(title, sev, "investigating", msg, dash?.services?.firstOrNull()?.id)
                    },
                    enabled = title.isNotBlank()
                ) { Text("Công bố") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Hủy") } }
        )
    }

    val target = editingInc
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editingInc = null },
            title = { Text("Cập nhật sự cố #${target.id}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("investigating", "identified", "monitoring", "resolved").forEach { st ->
                        OutlinedButton(
                            onClick = {
                                editingInc = null
                                viewModel.updateIncidentStatus(target.id, st, "Cập nhật từ Admin Android App sang ${statusVietnameseLabel(st)}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(statusVietnameseLabel(st), color = statusColor(st), fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editingInc = null }) { Text("Đóng") } }
        )
    }
}

@Composable
private fun AdminMaintenanceTab(uiState: AppUiState, viewModel: AppViewModel) {
    val dash = uiState.adminDashboard
    val maints = dash?.maintenances.orEmpty()
    var showCreate by remember { mutableStateOf(false) }
    var editingMaint by remember { mutableStateOf<MaintenanceDto?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!uiState.successMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() }) }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Lịch Bảo trì (${maints.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(onClick = { showCreate = true }) { Text("+ Tạo lịch") }
            }
        }
        items(maints, key = { it.id }) { m ->
            ElevatedCard(
                modifier = Modifier.fillMaxWidth().clickable { editingMaint = m },
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(statusVietnameseLabel(m.status), color = statusColor(m.status), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Text("${m.scheduledAt} -> ${m.expectedEnd}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Tạo Lịch Bảo Trì") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tiêu đề bảo trì") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Mô tả chi tiết") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreate = false
                        viewModel.createMaintenance(title, desc, "scheduled", dash?.services?.firstOrNull()?.id)
                    },
                    enabled = title.isNotBlank()
                ) { Text("Lưu lịch") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Hủy") } }
        )
    }

    val target = editingMaint
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editingMaint = null },
            title = { Text("Trạng thái bảo trì #${target.id}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("scheduled", "in_progress", "completed", "cancelled").forEach { st ->
                        OutlinedButton(
                            onClick = {
                                editingMaint = null
                                viewModel.updateMaintenanceStatus(target.id, st)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(statusVietnameseLabel(st), color = statusColor(st), fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editingMaint = null }) { Text("Đóng") } }
        )
    }
}

@Composable
private fun AdminFifoTab(uiState: AppUiState, viewModel: AppViewModel) {
    val queue = uiState.fifoQueue
    var selectedReport by remember { mutableStateOf<FifoReportDto?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = true, message = uiState.errorMessage, onClose = { viewModel.clearFeedback() }) }
        }
        if (!uiState.successMessage.isNullOrBlank()) {
            item { FeedbackBanner(isError = false, message = uiState.successMessage, onClose = { viewModel.clearFeedback() }) }
        }

        if (queue == null) {
            item { Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            return@LazyColumn
        }

        item {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text("Tổng: ${queue.summary.total}") })
                AssistChip(onClick = {}, label = { Text("Chờ: ${queue.summary.pending}") })
                AssistChip(onClick = {}, label = { Text("Đang xử lý: ${queue.summary.inProgress}") })
                AssistChip(onClick = {}, label = { Text("Xong: ${queue.summary.resolved}") })
            }
        }

        if (queue.incidents.isEmpty()) {
            item { Text("Hàng đợi FIFO hiện đang trống.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(queue.incidents, key = { it.id }) { rep ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().clickable { selectedReport = rep },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${rep.fifoRank} • ${rep.title}",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(color = statusColor(rep.status).copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    rep.statusLabel.ifBlank { statusVietnameseLabel(rep.status) },
                                    color = statusColor(rep.status),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            "${rep.serviceName} • ${rep.location} • ${rep.reporterName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(rep.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    val target = selectedReport
    if (target != null) {
        var note by remember(target.id) { mutableStateOf(target.adminNote) }
        val decodedBitmap = remember(target.screenshotData) {
            decodeDataUriBitmap(target.screenshotData)
        }
        AlertDialog(
            onDismissRequest = { selectedReport = null },
            title = { Text("Báo cáo #${target.id} (${target.fifoRank})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(target.title, fontWeight = FontWeight.Bold)
                    Text("SV: ${target.reporterName} (${target.reporterEmail})", style = MaterialTheme.typography.bodySmall)
                    Text("Dịch vụ: ${target.serviceName} • Vị trí: ${target.location}", style = MaterialTheme.typography.bodySmall)
                    Text(target.description, style = MaterialTheme.typography.bodySmall)
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap.asImageBitmap(),
                            contentDescription = "Ảnh đính kèm",
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Ghi chú xử lý Admin") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val rid = target.id
                                selectedReport = null
                                viewModel.updateFifoStatus(rid, "in_progress", note)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Đang xử lý") }
                        Button(
                            onClick = {
                                val rid = target.id
                                selectedReport = null
                                viewModel.updateFifoStatus(rid, "resolved", note.ifBlank { "Đã khắc phục xong." })
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Hoàn thành") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val rid = target.id
                        selectedReport = null
                        viewModel.deleteFifoReport(rid)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = StatusRed)
                ) { Text("Xóa báo cáo") }
            },
            dismissButton = {
                TextButton(onClick = { selectedReport = null }) { Text("Đóng") }
            }
        )
    }
}

private fun decodeDataUriBitmap(dataUri: String?): android.graphics.Bitmap? {
    if (dataUri.isNullOrBlank()) return null
    return try {
        val commaIdx = dataUri.indexOf(',')
        val b64 = if (commaIdx >= 0) dataUri.substring(commaIdx + 1) else dataUri
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}
