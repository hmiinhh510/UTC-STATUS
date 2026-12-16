package vn.edu.uth.status.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val UthTeal = Color(0xFF006B68)
val UthTealBright = Color(0xFF2DD4BF)
val UthTealDark = Color(0xFF004F4D)

val StatusGreen = Color(0xFF16A34A)
val StatusYellow = Color(0xFFD97706)
val StatusOrange = Color(0xFFEA580C)
val StatusRed = Color(0xFFDC2626)
val StatusAmber = Color(0xFFB45309)

private val LightColorScheme = lightColorScheme(
    primary = UthTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F3F0),
    onPrimaryContainer = Color(0xFF00201F),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F3F0),
    onSecondaryContainer = Color(0xFF00201F),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = StatusRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = UthTealBright,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF161A20),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E242D),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Composable
fun UthStatusTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content
    )
}

fun statusColor(status: String): Color = when (status) {
    "operational", "resolved", "completed" -> StatusGreen
    "degraded", "scheduled", "identified" -> StatusYellow
    "partial_outage", "monitoring" -> StatusOrange
    "major_outage", "investigating", "critical", "high" -> StatusRed
    "maintenance", "in_progress", "pending" -> StatusAmber
    else -> UthTeal
}

fun statusVietnameseLabel(status: String): String = when (status) {
    "operational" -> "Hoạt động tốt"
    "degraded" -> "Hiệu năng giảm"
    "partial_outage" -> "Gián đoạn một phần"
    "major_outage" -> "Sự cố nghiêm trọng"
    "maintenance" -> "Đang bảo trì"
    "investigating" -> "Đang điều tra"
    "identified" -> "Đã xác định"
    "monitoring" -> "Đang theo dõi"
    "resolved" -> "Đã khắc phục"
    "scheduled" -> "Sắp diễn ra"
    "in_progress" -> "Đang thực hiện"
    "completed" -> "Hoàn tất"
    "cancelled" -> "Đã hủy"
    "pending" -> "Chờ xử lý"
    "rejected" -> "Từ chối"
    else -> status
}
