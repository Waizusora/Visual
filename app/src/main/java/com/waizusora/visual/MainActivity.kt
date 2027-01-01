package com.waizusora.visual

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.waizusora.visual.storage.AllFilesAccessManager

class MainActivity : ComponentActivity() {

    private var hasStorageAccess by mutableStateOf(false)
    private var settingsLaunchFailed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshStorageAccess()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = if (hasStorageAccess) {
                                "Storage access is ready"
                            } else {
                                "All Files Access required"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                        )

                        Text(
                            text = if (hasStorageAccess) {
                                "Visual can now scan accessible shared storage."
                            } else {
                                "Visual needs All Files Access to find and display photos across shared storage."
                            },
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )

                        if (!hasStorageAccess) {
                            Button(
                                onClick = ::openAllFilesAccessSettings,
                                modifier = Modifier.padding(top = 20.dp),
                            ) {
                                Text("Grant access")
                            }
                        }

                        if (settingsLaunchFailed) {
                            Text(
                                text = "Unable to open the storage access settings on this device.",
                                modifier = Modifier.padding(top = 12.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        Text(
                            text = "Visual",
                            modifier = Modifier.padding(top = 28.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStorageAccess()
    }

    private fun refreshStorageAccess() {
        hasStorageAccess = AllFilesAccessManager.hasAccess()
        if (hasStorageAccess) {
            settingsLaunchFailed = false
        }
    }

    private fun openAllFilesAccessSettings() {
        settingsLaunchFailed = false

        try {
            startActivity(AllFilesAccessManager.createAppSettingsIntent(this))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(AllFilesAccessManager.createGeneralSettingsIntent())
            } catch (_: ActivityNotFoundException) {
                settingsLaunchFailed = true
            }
        }
    }
}
