package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import com.multiplatform.webview.web.NativeWebView
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import productcompare.shared.generated.resources.Res

@OptIn(ExperimentalResourceApi::class)
@Composable
actual fun rememberReviewEditorAssets(): ReviewEditorAssets? =
    produceState<ReviewEditorAssets?>(null) {
        value = withContext(Dispatchers.Default) {
            ReviewEditorAssets(
                javascript = Res.readBytes("files/review-editor.js").decodeToString(),
                stylesheet = Res.readBytes("files/review-editor.css").decodeToString()
            )
        }
    }.value

actual fun requestWebViewFocus(webView: NativeWebView?) {
    val browser = webView ?: return
    SwingUtilities.invokeLater {
        browser.uiComponent.requestFocusInWindow()
        browser.setFocus(true)
    }
}

actual fun evaluateNativeWebViewJavaScript(
    webView: NativeWebView?,
    script: String,
    onResult: ((String) -> Unit)?
): Boolean {
    val browser = webView ?: return false
    browser.evaluateJavaScript(script) { value ->
        if (value != null) {
            onResult?.invoke(value)
        }
    }
    return true
}
