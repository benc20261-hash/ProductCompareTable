package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import com.multiplatform.webview.web.NativeWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import productcompare.shared.generated.resources.Res

@OptIn(ExperimentalResourceApi::class)
@Composable
actual fun rememberReviewEditorAssets(): ReviewEditorAssets? =
    produceState<ReviewEditorAssets?>(null) {
        value = withContext(Dispatchers.Default) {
            val js = runCatching {
                Res.readBytes("files/review-editor.js").decodeToString()
            }.getOrElse {
                EmbeddedReviewEditorAssets.javascript()
            }
            val css = runCatching {
                Res.readBytes("files/review-editor.css").decodeToString()
            }.getOrElse {
                EmbeddedReviewEditorAssets.stylesheet()
            }
            ReviewEditorAssets(
                javascript = js,
                stylesheet = css
            )
        }
    }.value

actual fun requestWebViewFocus(webView: NativeWebView?) {
    val wkWebView = webView ?: return
    if (NSThread.isMainThread) {
        wkWebView.becomeFirstResponder()
    } else {
        dispatch_async(dispatch_get_main_queue()) {
            wkWebView.becomeFirstResponder()
        }
    }
}

actual fun evaluateNativeWebViewJavaScript(
    webView: NativeWebView?,
    script: String,
    onResult: ((String) -> Unit)?
): Boolean {
    val wkWebView = webView ?: return false
    val execute: () -> Unit = {
        wkWebView.evaluateJavaScript(script) { result, error ->
            if (onResult == null) return@evaluateJavaScript
            if (error == null) {
                onResult(result?.toString() ?: "")
            } else {
                onResult("")
            }
        }
    }
    if (NSThread.isMainThread) {
        execute()
    } else {
        dispatch_async(dispatch_get_main_queue(), execute)
    }
    return true
}
