package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.example.myapp.ui.theme.MyAppTheme
import com.example.myapp.viewmodel.DeepFakeViewModel
import com.example.myapp.viewmodel.HistoryViewModel

class MainActivity : ComponentActivity() {
    private val scannerViewModel: DeepFakeViewModel by viewModels()
    private val historyViewModel: HistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyAppTheme {
                MainTabbedApp(scannerViewModel, historyViewModel)
            }
        }
    }
}

@Composable
fun MainTabbedApp(
    scannerViewModel: DeepFakeViewModel,
    historyViewModel: HistoryViewModel
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Scanner") },
                    icon = { Icon(Icons.Default.QrCodeScanner, null) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        historyViewModel.refreshHistory()
                    },
                    label = { Text("History") },
                    icon = { Icon(Icons.Default.History, null) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> MediaUploader(viewModel = scannerViewModel)
                1 -> HistoryScreen(viewModel = historyViewModel)
            }
        }
    }
}