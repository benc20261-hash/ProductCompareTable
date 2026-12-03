package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.example.ui.ProductCompareSharedApp
import dev.datlag.kcef.KCEF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun main() = application {
    var initialized by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var initializationError by remember { mutableStateOf<String?>(null) }
    var restartRequired by remember { mutableStateOf(false) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "ProductCompareKMP"
    ) {
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                KCEF.init(
                    builder = {
                        // This KCEF version expects the legacy macOS JCEF bundle layout.
                        installDir(
                            File(
                                System.getProperty("user.home"),
                                ".productcompare/kcef-bundle-jbr-17.0.10"
                            )
                        )
                        download {
                            github {
                                release("jbr-release-17.0.10b1087.23")
                            }
                        }
                        progress {
                            onDownloading { downloadProgress = it }
                            onInitialized { initialized = true }
                        }
                    },
                    onError = { error ->
                        initializationError = error?.message
                            ?: "The desktop web editor could not be initialized."
                    },
                    onRestartRequired = { restartRequired = true }
                )
            }
        }

        DisposableEffect(Unit) {
            onDispose { KCEF.disposeBlocking() }
        }

        when {
            initializationError != null -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Web editor initialization failed", style = MaterialTheme.typography.titleMedium)
                Text(initializationError!!)
            }
            restartRequired -> Text("Restart ProductCompare to finish setting up the web editor.")
            initialized -> ProductCompareSharedApp()
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Preparing the web editor (${(downloadProgress * 100).toInt()}%)")
            }
        }
    }
}
