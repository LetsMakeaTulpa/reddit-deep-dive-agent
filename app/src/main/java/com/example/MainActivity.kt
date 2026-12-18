package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.ResearchScreen
import com.example.ui.ResearchViewModel
import com.example.ui.theme.RedditDeepDiveTheme
import kotlinx.serialization.Serializable

@Serializable
data object ResearchWorkspaceRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            RedditDeepDiveTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = ResearchWorkspaceRoute
                    ) {
                        composable<ResearchWorkspaceRoute> {
                            val researchViewModel: ResearchViewModel = viewModel()
                            ResearchScreen(viewModel = researchViewModel)
                        }
                    }
                }
            }
        }
    }
}
