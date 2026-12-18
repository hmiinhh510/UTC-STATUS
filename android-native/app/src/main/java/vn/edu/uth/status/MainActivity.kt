package vn.edu.uth.status

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.edu.uth.status.ui.screens.AdminHomeScreen
import vn.edu.uth.status.ui.screens.AuthScreen
import vn.edu.uth.status.ui.screens.MaintenanceLockScreen
import vn.edu.uth.status.ui.screens.StudentHomeScreen
import vn.edu.uth.status.ui.theme.UthStatusTheme
import vn.edu.uth.status.ui.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AppViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()

            UthStatusTheme(darkTheme = uiState.isDarkMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val user = uiState.currentUser
                    val lock = uiState.maintenanceLock

                    when {
                        uiState.isBootstrapping -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        lock != null && lock.locked && user?.role != "admin" && !uiState.bypassMaintenanceForAdminLogin -> {
                            MaintenanceLockScreen(
                                lock = lock,
                                onRefresh = { vm.bootstrap() }
                            )
                        }

                        user == null -> {
                            AuthScreen(
                                uiState = uiState,
                                onLogin = { acc, pw, remember -> vm.login(acc, pw, remember) },
                                onClearSavedCredentials = { vm.clearSavedCredentials() },
                                onRequestRegisterOtp = { fn, un, em, pw -> vm.requestRegisterOtp(fn, un, em, pw) },
                                onVerifyRegisterOtp = { otp -> vm.verifyRegisterOtp(otp) },
                                onCancelRegisterOtp = { vm.cancelRegisterOtp() },
                                onRequestForgotOtp = { acc, em -> vm.requestForgotOtp(acc, em) },
                                onVerifyForgotOtp = { otp, npw, done -> vm.verifyForgotOtp(otp, npw, done) },
                                onCancelForgotOtp = { vm.cancelForgotOtp() },
                                onToggleTheme = { vm.toggleDarkMode() },
                                onDismissFeedback = { vm.clearFeedback() }
                            )
                        }

                        user.role == "admin" -> {
                            AdminHomeScreen(uiState = uiState, viewModel = vm)
                        }

                        else -> {
                            StudentHomeScreen(uiState = uiState, viewModel = vm)
                        }
                    }
                }
            }
        }
    }
}
