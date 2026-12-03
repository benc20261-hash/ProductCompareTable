package com.example.ui.components

import androidx.compose.runtime.Composable
import com.multiplatform.webview.web.NativeWebView

data class ReviewEditorAssets(
    val javascript: String,
    val stylesheet: String
)

@Composable
expect fun rememberReviewEditorAssets(): ReviewEditorAssets?

expect fun requestWebViewFocus(webView: NativeWebView?)

expect fun evaluateNativeWebViewJavaScript(
    webView: NativeWebView?,
    script: String,
    onResult: ((String) -> Unit)? = null
): Boolean
