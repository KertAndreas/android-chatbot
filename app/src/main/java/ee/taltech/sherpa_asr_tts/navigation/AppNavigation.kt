package ee.taltech.sherpa_asr_tts.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ee.taltech.sherpa_asr_tts.ui.auth.AuthViewModel
import ee.taltech.sherpa_asr_tts.ui.auth.LoginScreen
import ee.taltech.sherpa_asr_tts.ui.auth.RegisterScreen

/**
 * Navigation routes for the app
 */
object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val CHAT = "chat"
    const val HISTORY = "history"
    const val MEMORY = "memory"
    const val ASR_TTS_TEST = "asr_tts_test"
}

/**
 * Main navigation host for the app
 */
@Composable
fun AppNavigation(
    authViewModel: AuthViewModel,
    chatContent: @Composable (onNavigateToHistory: () -> Unit, onNavigateToMemory: () -> Unit, onNavigateToAsrTtsTest: () -> Unit, onLogout: () -> Unit) -> Unit,
    historyContent: @Composable (onNavigateToChat: () -> Unit, onSelectSession: (String) -> Unit) -> Unit = { _, _ -> },
    memoryContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { _ -> },
    asrTtsTestContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { _ -> },
    navController: NavHostController = rememberNavController()
) {
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    
    // Determine start destination based on login state
    val startDestination = if (isLoggedIn) Routes.CHAT else Routes.LOGIN
    
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                authViewModel = authViewModel,
                onNavigateToRegister = {
                    navController.navigate(Routes.REGISTER)
                },
                onLoginSuccess = {
                    navController.navigate(Routes.CHAT) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }
        
        composable(Routes.REGISTER) {
            RegisterScreen(
                authViewModel = authViewModel,
                onNavigateToLogin = {
                    navController.popBackStack()
                },
                onRegisterSuccess = {
                    navController.navigate(Routes.CHAT) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }
        
        composable(Routes.CHAT) {
            chatContent(
                { navController.navigate(Routes.HISTORY) },
                { navController.navigate(Routes.MEMORY) },
                { navController.navigate(Routes.ASR_TTS_TEST) },
                {
                    authViewModel.logout()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.CHAT) { inclusive = true }
                    }
                }
            )
        }
        
        composable(Routes.HISTORY) {
            historyContent(
                { navController.popBackStack() },
                { sessionId ->
                    // Navigate back to chat with the selected session
                    navController.popBackStack()
                }
            )
        }
        
        composable(Routes.MEMORY) {
            memoryContent(
                { navController.popBackStack() }
            )
        }
        
        composable(Routes.ASR_TTS_TEST) {
            asrTtsTestContent(
                { navController.popBackStack() }
            )
        }
    }
}