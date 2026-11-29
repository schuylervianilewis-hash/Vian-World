package com.example.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.feature.element.CustomTabLauncher
import com.example.feature.pwa.PwaEditActivity
import com.example.feature.pwa.PwaListScreen
import com.example.feature.pwa.PwaPermissionManager
import com.example.feature.pwa.PwaPlayerActivity
import com.example.feature.sidebar.ElementMetadataStore

/** Combined Settings view over the existing PWA library and Link manager. */
@Composable
fun PwaLinksManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("PWAs") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Links") })
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (selectedTab == 0) {
                PwaListScreen(
                    isPicking = false,
                    onBack = onBack,
                    onSelectForGrid = {},
                    onOpenEdit = { pwa ->
                        context.startActivity(Intent(context, PwaEditActivity::class.java).apply {
                            putExtra("PWA_ID", pwa.id)
                        })
                    },
                    onLaunchPlayer = { pwa ->
                        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
                        val orientation = prefs.getString("pwa_pref_${pwa.id}_orientation", "manifest") ?: "manifest"
                        val closeButton = prefs.getString("pwa_pref_${pwa.id}_close_button", "show") ?: "show"
                        val policy = PwaPermissionManager.getPolicy(context, pwa.id)
                        context.startActivity(Intent(context, PwaPlayerActivity::class.java).apply {
                            putExtra("PWA_ID", pwa.id)
                            putExtra("PREF_ORIENTATION", orientation)
                            putExtra("PREF_CLOSE_BUTTON", closeButton)
                            putExtra("PERM_INTERNET", policy.internetAllowed)
                            putExtra("PERM_FILES", policy.filesAllowed)
                            putExtra("PERM_CAMERA", policy.cameraAllowed)
                            putExtra("PERM_MICROPHONE", policy.microphoneAllowed)
                            putExtra("PERM_LOCATION", policy.locationAllowed)
                            putExtra("PERM_SOUND", policy.soundAllowed)
                        })
                    }
                )
            } else {
                LinkPickerScreen(
                    managementMode = true,
                    onLinkSelected = { elementId ->
                        ElementMetadataStore.get(context, elementId)?.let { link ->
                            CustomTabLauncher.openLink(context, link.target, link.browserPackage)
                        }
                    },
                    onCancel = onBack
                )
            }
        }
    }
}
