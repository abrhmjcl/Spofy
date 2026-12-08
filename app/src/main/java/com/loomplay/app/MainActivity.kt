package com.loomplay.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.loomplay.app.core.design.LocalLoomPlayColors
import com.loomplay.app.core.design.LoomPlayTheme

class LoomPlayApplication : Application()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var darkTheme by remember { mutableStateOf(true) }
            LoomPlayTheme(darkTheme = darkTheme) {
                LoomPlayResponsiveShell(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme }
                )
            }
        }
    }
}

@Composable
fun LoomPlayResponsiveShell(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val colors = LocalLoomPlayColors.current
    val tabs = listOf("Charts", "Search", "Mixer", "Library")
    var selectedTab by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val isCompact = maxWidth < 600.dp
        val isWide = maxWidth >= 840.dp

        if (isCompact) {
            Scaffold(
                containerColor = colors.background,
                bottomBar = {
                    NavigationBar(containerColor = colors.surface) {
                        tabs.forEachIndexed { idx, label ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {},
                                label = { Text(label) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = tabs[selectedTab],
                        color = colors.textPrimary
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(containerColor = colors.surface) {
                    tabs.forEachIndexed { idx, label ->
                        NavigationRailItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = {},
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(modifier = Modifier.weight(if (isWide) 1.08f else 1f)) {
                        Text(text = tabs[selectedTab], color = colors.textPrimary)
                    }
                    if (isWide) {
                        Column(modifier = Modifier.weight(0.92f)) {
                            Text(text = "Karaoke & Queue", color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
