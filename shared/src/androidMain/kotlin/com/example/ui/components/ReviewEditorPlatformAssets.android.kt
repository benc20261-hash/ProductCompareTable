package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.multiplatform.webview.web.NativeWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val reviewEditorResourceDirectory =
    "composeResources/productcompare.shared.generated.resources/files"

@Composable
actual fun rememberReviewEditorAssets(): ReviewEditorAssets? {
    val context = LocalContext.current
    return produceState<ReviewEditorAssets?>(null, context) {
        value = withContext(Dispatchers.IO) {
            ReviewEditorAssets(
                javascript = context.assets.open("$reviewEditorResourceDirectory/review-editor.js")
                    .bufferedReader()
                    .use { it.readText() },
                stylesheet = context.assets.open("$reviewEditorResourceDirectory/review-editor.css")
                    .bufferedReader()
                    .use { it.readText() }
            )
        }
    }.value
}

actual fun requestWebViewFocus(webView: NativeWebView?) = Unit

actual fun evaluateNativeWebViewJavaScript(
    webView: NativeWebView?,
    script: String,
    onResult: ((String) -> Unit)?
): Boolean = false
