package vn.edu.uth.status.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.uth.status.ui.theme.StatusAmber
import vn.edu.uth.status.ui.theme.StatusGreen
import vn.edu.uth.status.ui.theme.StatusRed
import vn.edu.uth.status.ui.viewmodel.AppUiState
import vn.edu.uth.status.ui.viewmodel.AppViewModel

@Composable
fun AiAgentChatView(
    uiState: AppUiState,
    viewModel: AppViewModel,
    onActionNavigate: (String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val role = uiState.currentUser?.role ?: "student"
    val roleTitle = if (role == "admin") "Chế độ Quản trị viên" else "Chế độ Sinh viên"

    Column(modifier = Modifier.fillMaxSize()) {
        // Agent Mode Header Strip
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("UTH AI Agent • $roleTitle", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { viewModel.clearAgentChat() }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Làm mới Agent", modifier = Modifier.size(18.dp))
                }
            }
        }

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
                        modifier = Modifier.widthIn(max = 325.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Tool Execution Trace Pills
                            if (!msg.isUser && msg.toolTraces.isNotEmpty()) {
                                msg.toolTraces.forEach { trace ->
                                    val pillColor = when (trace.status) {
                                        "ok" -> StatusGreen
                                        "pending", "needs_input" -> StatusAmber
                                        "denied", "error" -> StatusRed
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Surface(
                                        color = pillColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "⚡ ${trace.label}${if (trace.summary.isNotBlank()) ": ${trace.summary}" else ""}",
                                            color = pillColor,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = msg.text,
                                color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            // Admin Confirmation Card
                            val pending = msg.pendingConfirmation
                            if (!msg.isUser && pending != null) {
                                Surface(
                                    color = StatusAmber.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(16.dp))
                                            Text(pending.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, color = StatusAmber)
                                        }
                                        Text(pending.summary, style = MaterialTheme.typography.bodySmall)
                                        when (msg.confirmationStatus) {
                                            "confirmed" -> Text("✓ Đã xác nhận thực thi.", color = StatusGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            "cancelled" -> Text("Đã hủy thao tác.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                                            else -> {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                    OutlinedButton(
                                                        onClick = { viewModel.cancelAgentAction(msg.id) },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Hủy") }
                                                    Button(
                                                        onClick = { viewModel.confirmAgentAction(msg.id, pending) },
                                                        enabled = !uiState.isChatLoading,
                                                        modifier = Modifier.weight(1.4f)
                                                    ) { Text("Xác nhận") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Action Triggers
                            if (!msg.isUser && msg.actions.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    msg.actions.forEach { act ->
                                        OutlinedButton(
                                            onClick = {
                                                if (!act.question.isNullOrBlank()) {
                                                    viewModel.sendAiMessage(act.question)
                                                } else {
                                                    onActionNavigate(act.action)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(act.label, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            if (msg.timestamp.isNotBlank()) {
                                Text(
                                    "${msg.timestamp} • UTH AI Agent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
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
                        Text("AI Agent đang phân tích & thực thi...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Role Suggestion Chips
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
                placeholder = { Text("Ra lệnh hoặc hỏi AI Agent...") },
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
