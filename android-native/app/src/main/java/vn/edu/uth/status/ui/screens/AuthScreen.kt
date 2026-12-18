package vn.edu.uth.status.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import vn.edu.uth.status.R
import vn.edu.uth.status.ui.theme.statusColor
import vn.edu.uth.status.ui.theme.statusVietnameseLabel
import vn.edu.uth.status.ui.viewmodel.AppUiState
import vn.edu.uth.status.util.UthEmailHelper

private enum class AuthTab(val label: String) {
    LOGIN("Đăng nhập"),
    REGISTER("Đăng ký SV"),
    FORGOT("Quên MK")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    uiState: AppUiState,
    onLogin: (String, String, Boolean) -> Unit,
    onClearSavedCredentials: () -> Unit,
    onRequestRegisterOtp: (String, String, String, String) -> Unit,
    onVerifyRegisterOtp: (String) -> Unit,
    onCancelRegisterOtp: () -> Unit,
    onRequestForgotOtp: (String, String) -> Unit,
    onVerifyForgotOtp: (String, String, () -> Unit) -> Unit,
    onCancelForgotOtp: () -> Unit,
    onToggleTheme: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AuthTab.LOGIN) }

    // Login state (auto-filled when saved)
    var loginAccount by remember { mutableStateOf(uiState.savedAccount) }
    var loginPassword by remember { mutableStateOf(uiState.savedPassword) }
    var rememberCredentials by remember { mutableStateOf(uiState.rememberCredentials) }
    var showLoginPassword by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.rememberCredentials, uiState.savedAccount, uiState.savedPassword) {
        rememberCredentials = uiState.rememberCredentials
        if (uiState.rememberCredentials) {
            if (uiState.savedAccount.isNotBlank()) loginAccount = uiState.savedAccount
            if (uiState.savedPassword.isNotBlank()) loginPassword = uiState.savedPassword
        }
    }

    // Register state
    var regFullName by remember { mutableStateOf("") }
    var regUsername by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regEmailManuallyEdited by remember { mutableStateOf(false) }
    var regPassword by remember { mutableStateOf("") }
    var regOtp by remember { mutableStateOf("") }

    // Forgot state
    var forgotAccount by remember { mutableStateOf("") }
    var forgotEmail by remember { mutableStateOf("") }
    var forgotOtp by remember { mutableStateOf("") }
    var forgotNewPassword by remember { mutableStateOf("") }

    val suggestedEmail = remember(regFullName, regUsername) {
        UthEmailHelper.suggestUthStudentEmail(regFullName, regUsername)
    }
    LaunchedEffect(suggestedEmail) {
        if (!regEmailManuallyEdited && suggestedEmail != null) {
            regEmail = suggestedEmail
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.uth_mark),
                            contentDescription = "UTH Logo",
                            modifier = Modifier.height(28.dp),
                            contentScale = ContentScale.Fit
                        )
                        Text("UTH STATUS", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (uiState.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Đổi giao diện Sáng/Tối"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.errorMessage.isNullOrBlank()) {
                FeedbackBanner(
                    isError = true,
                    message = uiState.errorMessage,
                    onClose = onDismissFeedback
                )
            }
            if (!uiState.successMessage.isNullOrBlank()) {
                FeedbackBanner(
                    isError = false,
                    message = uiState.successMessage,
                    onClose = onDismissFeedback
                )
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Cổng Xác Thực & Trạng Thái Dịch Vụ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Đại học Giao thông Vận tải TP.HCM",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TabRow(
                        selectedTabIndex = activeTab.ordinal,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AuthTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = {
                                    activeTab = tab
                                    onDismissFeedback()
                                },
                                text = { Text(tab.label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                            )
                        }
                    }

                    when (activeTab) {
                        AuthTab.LOGIN -> {
                            OutlinedTextField(
                                value = loginAccount,
                                onValueChange = { loginAccount = it },
                                label = { Text("Email sinh viên hoặc MSSV") },
                                placeholder = { Text("annv0123@ut.edu.vn hoặc 2251120123") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = loginPassword,
                                onValueChange = { loginPassword = it },
                                label = { Text("Mật khẩu") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showLoginPassword = !showLoginPassword }) {
                                        Icon(
                                            if (showLoginPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Hiện/Ẩn mật khẩu"
                                        )
                                    }
                                },
                                visualTransformation = if (showLoginPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { rememberCredentials = !rememberCredentials },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = rememberCredentials,
                                    onCheckedChange = { rememberCredentials = it }
                                )
                                Text(
                                    text = "Lưu tài khoản & mật khẩu (tự động điền)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (uiState.rememberCredentials && uiState.savedAccount.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Đã tự động điền thông tin đã lưu",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(
                                        onClick = {
                                            loginAccount = ""
                                            loginPassword = ""
                                            rememberCredentials = false
                                            onClearSavedCredentials()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Xóa đã lưu", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Button(
                                onClick = { onLogin(loginAccount, loginPassword, rememberCredentials) },
                                enabled = !uiState.isBusy && loginAccount.isNotBlank() && loginPassword.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (uiState.isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Text("Đăng nhập hệ thống", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        AuthTab.REGISTER -> {
                            val pending = uiState.registerOtpPending
                            if (pending == null) {
                                OutlinedTextField(
                                    value = regFullName,
                                    onValueChange = { regFullName = it },
                                    label = { Text("Họ và tên sinh viên") },
                                    placeholder = { Text("Ví dụ: Nguyễn Văn An") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = regUsername,
                                    onValueChange = { regUsername = it },
                                    label = { Text("Mã số sinh viên / Tên đăng nhập") },
                                    placeholder = { Text("Ví dụ: 2251120123") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = regEmail,
                                    onValueChange = {
                                        regEmailManuallyEdited = true
                                        regEmail = it
                                    },
                                    label = { Text("Email sinh viên (@ut.edu.vn)") },
                                    placeholder = { Text("annv0123@ut.edu.vn") },
                                    supportingText = {
                                        if (suggestedEmail != null) {
                                            Text("Gợi ý chuẩn trường: $suggestedEmail")
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = regPassword,
                                    onValueChange = { regPassword = it },
                                    label = { Text("Mật khẩu (tối thiểu 6 ký tự)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { onRequestRegisterOtp(regFullName, regUsername, regEmail, regPassword) },
                                    enabled = !uiState.isBusy && regFullName.isNotBlank() && regUsername.isNotBlank() && regEmail.isNotBlank() && regPassword.length >= 6,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Nhận mã OTP qua Gmail", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Text(
                                    "Nhập mã OTP 6 chữ số đã gửi tới ${pending.maskedEmail}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                OutlinedTextField(
                                    value = regOtp,
                                    onValueChange = { if (it.length <= 6) regOtp = it },
                                    label = { Text("Mã xác thực OTP (6 số)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = onCancelRegisterOtp,
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Quay lại") }
                                    Button(
                                        onClick = { onVerifyRegisterOtp(regOtp) },
                                        enabled = !uiState.isBusy && regOtp.trim().length == 6,
                                        modifier = Modifier.weight(1.4f)
                                    ) { Text("Xác nhận đăng ký") }
                                }
                            }
                        }

                        AuthTab.FORGOT -> {
                            val pending = uiState.forgotOtpPending
                            if (pending == null) {
                                OutlinedTextField(
                                    value = forgotAccount,
                                    onValueChange = { forgotAccount = it },
                                    label = { Text("Tên đăng nhập / MSSV") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = forgotEmail,
                                    onValueChange = { forgotEmail = it },
                                    label = { Text("Email đã đăng ký") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { onRequestForgotOtp(forgotAccount, forgotEmail) },
                                    enabled = !uiState.isBusy && forgotAccount.isNotBlank() && forgotEmail.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Gửi mã OTP khôi phục", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Text(
                                    "Nhập mã OTP đã gửi tới ${pending.maskedEmail} và mật khẩu mới",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                OutlinedTextField(
                                    value = forgotOtp,
                                    onValueChange = { if (it.length <= 6) forgotOtp = it },
                                    label = { Text("Mã OTP (6 số)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = forgotNewPassword,
                                    onValueChange = { forgotNewPassword = it },
                                    label = { Text("Mật khẩu mới (>= 6 ký tự)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(onClick = onCancelForgotOtp, modifier = Modifier.weight(1f)) {
                                        Text("Quay lại")
                                    }
                                    Button(
                                        onClick = {
                                            onVerifyForgotOtp(forgotOtp, forgotNewPassword) {
                                                forgotOtp = ""
                                                forgotNewPassword = ""
                                                activeTab = AuthTab.LOGIN
                                            }
                                        },
                                        enabled = !uiState.isBusy && forgotOtp.trim().length == 6 && forgotNewPassword.length >= 6,
                                        modifier = Modifier.weight(1.4f)
                                    ) {
                                        Text("Đặt lại mật khẩu")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Public Announcements Card (same concept as web portal, rendered natively)
            val pub = uiState.publicInfo
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Thông tin hệ thống Đại học GTVT TP.HCM",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "LỊCH BẢO TRÌ SẮP TỚI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (pub == null || pub.upcomingMaintenances.isEmpty()) {
                        Text(
                            "Chưa có lịch bảo trì nào sắp tới.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        pub.upcomingMaintenances.take(3).forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(color = statusColor(m.status).copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        statusVietnameseLabel(m.status),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor(m.status),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(m.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(
                        "THÔNG BÁO & SỰ CỐ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (pub == null || pub.activeIncidents.isEmpty()) {
                        Text(
                            "Mọi phân hệ CNTT hiện hoạt động bình thường.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        pub.activeIncidents.take(3).forEach { inc ->
                            Text("• ${inc.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackBanner(
    isError: Boolean,
    message: String,
    onClose: () -> Unit
) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircleOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(message, color = fg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Đóng", tint = fg, modifier = Modifier.size(16.dp))
            }
        }
    }
}
