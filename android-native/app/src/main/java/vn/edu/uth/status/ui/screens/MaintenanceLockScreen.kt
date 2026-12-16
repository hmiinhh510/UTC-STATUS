package vn.edu.uth.status.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.edu.uth.status.R
import vn.edu.uth.status.data.model.MaintenanceLockDto
import vn.edu.uth.status.ui.theme.StatusAmber

@Composable
fun MaintenanceLockScreen(
    lock: MaintenanceLockDto,
    onRefresh: () -> Unit,
    onAdminLoginClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.uth_mark),
                        contentDescription = "Logo UTH STATUS",
                        modifier = Modifier.height(48.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                "ĐANG BẢO TRÌ HỆ THỐNG",
                                fontWeight = FontWeight.Bold,
                                color = StatusAmber
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Build, contentDescription = null, tint = StatusAmber)
                        }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = lock.headline.ifBlank { "Trang web hiện đang tạm khóa để bảo trì hệ thống" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = lock.effectiveMessage.ifBlank {
                            "Trung tâm CNTT Đại học GTVT TP.HCM đang bảo trì hệ thống. Ứng dụng sẽ mở lại ngay khi hoàn tất."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    val m = lock.maintenance
                    if (m != null || !lock.expectedEnd.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (m != null && m.title.isNotBlank()) {
                                    Text(m.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                }
                                if (m != null && !m.affectedServices.isNullOrBlank()) {
                                    Text("Dịch vụ ảnh hưởng: ${m.affectedServices}", style = MaterialTheme.typography.bodySmall)
                                }
                                val endStr = lock.expectedEnd ?: m?.expectedEnd
                                if (!endStr.isNullOrBlank()) {
                                    Text("Dự kiến hoàn thành: $endStr", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kiểm tra lại trạng thái")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onAdminLoginClick) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đăng nhập Quản trị viên")
                    }
                }
            }
        }
    }
}
