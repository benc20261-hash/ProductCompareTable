package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalUriHandler
import com.example.model.PictureItem
import com.example.model.localFileUrl
import com.example.shared.getPlatformInfo
import com.multiplatform.webview.jsbridge.IJsMessageHandler
import com.multiplatform.webview.jsbridge.JsMessage
import com.multiplatform.webview.jsbridge.rememberWebViewJsBridge
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.NativeWebView
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewStateWithHTMLData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class SharedReviewProductData(
    val id: String,
    val name: String,
    val thumbnailPicture: PictureItem? = null
)

data class SharedReviewHeaderData(
    val reviewNumber: Int,
    val title: String,
    val rating: Int,
    val authorName: String,
    val createdDate: String,
    val product: SharedReviewProductData? = null
)

@Serializable
private data class ReviewImageClickMessage(val src: String)

@Serializable
private data class ReviewLinkClickMessage(val href: String)

@Serializable
private data class ReviewProductClickMessage(val productId: String = "")

private class ReviewHtmlMessageHandler<T>(
    private val method: String,
    private val serializer: kotlinx.serialization.KSerializer<T>,
    private val onMessage: (T) -> Unit
) : IJsMessageHandler {
    override fun methodName(): String = method

    override fun handle(message: JsMessage, navigator: WebViewNavigator?, callback: (String) -> Unit) {
        onMessage(Json.decodeFromString(serializer, message.params))
        callback("{}")
    }
}

@Composable
fun SharedReviewHtmlView(
    html: String,
    onImageClick: (String) -> Unit,
    header: SharedReviewHeaderData? = null,
    onProductClick: (() -> Unit)? = null,
    zoomPercent: Int = 100,
    pictures: List<PictureItem> = emptyList(),
    isHidden: Boolean = false,
    modifier: Modifier = Modifier
) {
    var readerDocument by remember(html, header) { mutableStateOf<String?>(null) }
    var imageUrlMappings by remember(html, header) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var nativeWebView by remember(html, header) { mutableStateOf<NativeWebView?>(null) }
    var webViewAttachTrigger by remember(html, header) { mutableIntStateOf(0) }
    val navigator = rememberWebViewNavigator()
    val bridge = rememberWebViewJsBridge(navigator)
    val uriHandler = LocalUriHandler.current
    val updatedOnImageClick by rememberUpdatedState(onImageClick)
    val updatedOnProductClick by rememberUpdatedState(onProductClick)
    val updatedImageUrlMappings by rememberUpdatedState(imageUrlMappings)
    val updatedOpenUri by rememberUpdatedState(uriHandler::openUri)
    val updatedZoomPercent by rememberUpdatedState(zoomPercent)
    val useLocalFileImages = remember { getPlatformInfo().isAndroid }
    val webViewState = readerDocument?.let { document ->
        rememberWebViewStateWithHTMLData(document, baseUrl = "https://review.local/")
    }

    LaunchedEffect(html, header, pictures, useLocalFileImages) {
        val (preparedBody, document) = withContext(Dispatchers.Default) {
            val preparedBody = prepareReviewHtmlForEditor(
                html = html,
                existingPictures = pictures,
                inlineLocalImages = !useLocalFileImages
            )
            val resolvedThumbSrc = header?.product?.thumbnailPicture?.let { pic ->
                val thumbHtml = """<img src="${escapeHtmlAttr(localFileUrl(pic.url))}">"""
                val preparedThumb = prepareReviewHtmlForEditor(
                    html = thumbHtml,
                    existingPictures = listOf(pic),
                    inlineLocalImages = !useLocalFileImages
                )
                Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(preparedThumb.html)
                    ?.groupValues
                    ?.getOrNull(1)
            }
            val builtHeaderHtml = header?.let { buildReviewHeaderHtml(it, resolvedThumbSrc) }.orEmpty()
            val page = buildReviewReaderPage(
                headerHtml = builtHeaderHtml,
                bodyHtml = preparedBody.html,
                initialZoomPercent = zoomPercent,
                allowLocalImageFiles = useLocalFileImages
            )
            preparedBody to page
        }
        imageUrlMappings = preparedBody.dataUrlToLocalUrl
        readerDocument = document
    }

    LaunchedEffect(bridge, webViewState != null) {
        if (webViewState == null) return@LaunchedEffect
        bridge.register(ReviewHtmlMessageHandler("reviewImageClicked", ReviewImageClickMessage.serializer()) {
            updatedOnImageClick(updatedImageUrlMappings[it.src] ?: it.src)
        })
        bridge.register(ReviewHtmlMessageHandler("reviewLinkClicked", ReviewLinkClickMessage.serializer()) {
            val href = it.href.trim()
            if (href.startsWith("https://", true) || href.startsWith("http://", true) || href.startsWith("mailto:", true)) {
                updatedOpenUri(href)
            }
        })
        bridge.register(ReviewHtmlMessageHandler("reviewProductClicked", ReviewProductClickMessage.serializer()) {
            updatedOnProductClick?.invoke()
        })
    }

    LaunchedEffect(webViewState, zoomPercent) {
        val state = webViewState ?: return@LaunchedEffect
        snapshotFlow { state.loadingState }.first { it == LoadingState.Finished }
        webViewAttachTrigger++
        val zoomJs = "typeof window.setReviewDocumentZoom === 'function' ? window.setReviewDocumentZoom($updatedZoomPercent) : null"
        if (!evaluateNativeWebViewJavaScript(nativeWebView, zoomJs)) {
            navigator.evaluateJavaScript(zoomJs)
        }
    }

    Box(modifier = modifier.background(Color(0xFFF1F5F9)).clipToBounds()) {
        val state = webViewState
        if (state == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            state.webSettings.isJavaScriptEnabled = true
            state.webSettings.backgroundColor = Color(0xFFF1F5F9)
            state.webSettings.iOSWebSettings.scrollEnabled = true
            state.webSettings.iOSWebSettings.bounces = true
            state.webSettings.androidWebSettings.allowFileAccess = useLocalFileImages
            WebView(
                state = state,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isHidden) 0f else if (webViewAttachTrigger >= 0) 1f else 1f)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            if (isHidden) {
                                placeable.place(-(placeable.width + 10_000), 0)
                            } else {
                                placeable.place(0, 0)
                            }
                        }
                    },
                navigator = navigator,
                webViewJsBridge = bridge,
                onCreated = { nw: NativeWebView -> nativeWebView = nw },
                onDispose = { nw: NativeWebView -> if (nativeWebView === nw) nativeWebView = null }
            )
        }
    }
}

private fun buildReviewHeaderHtml(
    header: SharedReviewHeaderData,
    resolvedThumbSrc: String?
): String {
    val starsHtml = buildString {
        repeat(5) { idx ->
            val color = if (idx < header.rating) "#f59e0b" else "#cbd5e1"
            append("""<span class="review-star" style="color:$color">&#9733;</span>""")
        }
    }
    val productHtml = header.product?.let { product ->
        val thumbMarkup = if (!resolvedThumbSrc.isNullOrBlank()) {
            """
            <img class="review-product-thumb" src="${escapeHtmlAttr(resolvedThumbSrc)}" alt="${escapeHtmlAttr(product.name)}" />
            <div class="review-product-thumb-fallback" style="display:none">&#128230;</div>
            """.trimIndent()
        } else {
            """<div class="review-product-thumb-fallback">&#128230;</div>"""
        }
        """
        <div class="review-product-box">
          <div class="review-product-thumb-wrap">
            $thumbMarkup
          </div>
          <div class="review-product-meta">
            <div class="review-product-label">PRODUCT</div>
            <div class="review-product-name">${escapeHtmlText(product.name)}</div>
          </div>
          <button type="button" class="review-product-btn" data-product-id="${escapeHtmlAttr(product.id)}">
            View Product &#8599;
          </button>
        </div>
        """.trimIndent()
    }.orEmpty()

    val authorName = header.authorName.ifBlank { "Verified Reviewer" }
    val authorInitial = authorName.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
    val dateHtml = if (header.createdDate.isNotBlank()) {
        """<span class="review-author-date">&bull; ${escapeHtmlText(header.createdDate)}</span>"""
    } else {
        ""
    }

    return """
    <section class="review-header-card">
      <div class="review-number-badge">REVIEW #${header.reviewNumber}</div>
      <h1 class="review-header-title">${escapeHtmlText(header.title.ifBlank { "Untitled Review" })}</h1>
      <div class="review-rating-pill">
        <span class="review-stars">$starsHtml</span>
        <span class="review-rating-value">${header.rating}.0</span>
      </div>
      $productHtml
      <div class="review-author-row">
        <div class="review-author-avatar">${escapeHtmlText(authorInitial)}</div>
        <span class="review-author-name">${escapeHtmlText(authorName)}</span>
        $dateHtml
      </div>
    </section>
    """.trimIndent()
}

private fun buildReviewReaderPage(
    headerHtml: String,
    bodyHtml: String,
    initialZoomPercent: Int,
    allowLocalImageFiles: Boolean
): String {
    val imageSources = "data: http: https: file:"
    val wrappedHeader = if (headerHtml.isNotBlank()) headerHtml else ""
    val bodyCardClass = if (headerHtml.isNotBlank()) "review-body-card" else "review-body-card review-body-card--standalone"
    return """
    <!doctype html>
    <html lang="en">
      <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src $imageSources; font-src data:; connect-src 'none'; base-uri 'none'; form-action 'none';">
        <style>
          * { box-sizing: border-box; }
          html, body {
            margin: 0;
            padding: 0;
            min-height: 100%;
            background: #f1f5f9;
            color: #1e293b;
            font: 16px/1.6 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
            overflow-x: hidden;
            overflow-y: auto;
            -webkit-overflow-scrolling: touch;
          }
          body {
            padding: 14px 12px 24px;
            overflow-wrap: anywhere;
          }
          .review-page-shell {
            width: 100%;
            margin: 0 auto;
            display: flex;
            flex-direction: column;
            gap: 14px;
          }
          .review-header-card {
            background: #ffffff;
            border: 1px solid #e2e8f0;
            border-radius: 18px;
            padding: 18px;
            display: flex;
            flex-direction: column;
            align-items: flex-start;
            gap: 12px;
          }
          .review-number-badge {
            display: inline-block;
            background: #eef2ff;
            color: #4f46e5;
            font-size: 11px;
            font-weight: 800;
            padding: 4px 10px;
            border-radius: 8px;
            line-height: 1.2;
          }
          .review-header-title {
            margin: 0;
            font-size: 22px;
            font-weight: 900;
            color: #0f172a;
            line-height: 1.28;
          }
          .review-rating-pill {
            display: inline-flex;
            align-items: center;
            gap: 6px;
            background: #fafafa;
            border: 1px solid #e2e8f0;
            border-radius: 10px;
            padding: 5px 10px;
          }
          .review-stars {
            display: inline-flex;
            align-items: center;
            gap: 2px;
            font-size: 15px;
            line-height: 1;
          }
          .review-rating-value {
            font-size: 13px;
            font-weight: 700;
            color: #0f172a;
          }
          .review-product-box {
            width: 100%;
            display: flex;
            align-items: center;
            gap: 12px;
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            border-radius: 14px;
            padding: 12px;
          }
          .review-product-thumb-wrap {
            width: 44px;
            height: 44px;
            border-radius: 8px;
            background: #ffffff;
            flex-shrink: 0;
            overflow: hidden;
            display: flex;
            align-items: center;
            justify-content: center;
          }
          .review-product-thumb {
            width: 100%;
            height: 100%;
            object-fit: contain;
            display: block;
          }
          .review-product-thumb-fallback {
            width: 100%;
            height: 100%;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 18px;
            color: #6366f1;
          }
          .review-product-meta {
            flex: 1;
            min-width: 0;
          }
          .review-product-label {
            font-size: 10px;
            font-weight: 700;
            color: #94a3b8;
            line-height: 1.2;
          }
          .review-product-name {
            font-size: 14px;
            font-weight: 700;
            color: #0f172a;
            line-height: 1.3;
            overflow-wrap: anywhere;
          }
          .review-product-btn {
            background: #ffffff;
            border: 1px solid #cbd5e1;
            border-radius: 10px;
            padding: 8px 12px;
            font-size: 12px;
            font-weight: 700;
            color: #0f172a;
            cursor: pointer;
            white-space: nowrap;
            flex-shrink: 0;
          }
          .review-author-row {
            display: flex;
            align-items: center;
            gap: 8px;
            flex-wrap: wrap;
          }
          .review-author-avatar {
            width: 26px;
            height: 26px;
            border-radius: 50%;
            background: #0f172a;
            color: #ffffff;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 11px;
            font-weight: 700;
            flex-shrink: 0;
          }
          .review-author-name {
            font-size: 13px;
            font-weight: 500;
            color: #475569;
          }
          .review-author-date {
            font-size: 12px;
            color: #94a3b8;
          }
          .review-body-card {
            background: #ffffff;
            border: 1px solid #e2e8f0;
            border-radius: 14px;
            padding: 18px 20px;
            width: 100%;
          }
          .review-body-card--standalone {
            min-height: 100%;
          }
          #review-content {
            zoom: ${initialZoomPercent.coerceIn(50, 200)}%;
            overflow-wrap: anywhere;
          }
          #review-content img {
            max-width: 100%;
            height: auto;
            cursor: zoom-in;
            content-visibility: auto;
            contain-intrinsic-size: 300px;
          }
          .review-table-scroll {
            width: 100%;
            max-width: 100%;
            overflow-x: auto;
            overscroll-behavior-x: contain;
            -webkit-overflow-scrolling: touch;
          }
          .review-table-scroll table {
            width: 720px !important;
            min-width: 720px !important;
            max-width: 720px !important;
            table-layout: fixed !important;
            border-collapse: collapse;
            margin: 1em 0;
          }
          .review-table-scroll col {
            width: auto !important;
            min-width: 0 !important;
          }
          .review-table-scroll th,
          .review-table-scroll td {
            width: auto !important;
            min-width: 0 !important;
            border: 1px solid #cbd5e1;
            padding: 7px 9px;
            vertical-align: top;
            white-space: normal !important;
            overflow-wrap: anywhere;
            word-break: break-word;
          }
          .review-table-scroll th {
            background: #f1f5f9;
            font-weight: 700;
          }
          #review-content a { color: #2563eb; text-decoration: underline; }
          #review-content ul, #review-content ol { padding-left: 1.5em; }
          #review-content blockquote { margin: 0.8em 0; border-left: 3px solid #94a3b8; padding-left: 1em; color: #475569; }
          #review-content pre { white-space: pre-wrap; overflow-wrap: anywhere; }
        </style>
      </head>
      <body>
        <div class="review-page-shell">
          $wrappedHeader
          <section class="$bodyCardClass">
            <main id="review-content">$bodyHtml</main>
          </section>
        </div>
        <script>
          window.setReviewDocumentZoom = zoomPercent => {
            const content = document.getElementById('review-content');
            if (content) {
              content.style.zoom = Math.max(50, Math.min(200, zoomPercent)) + '%';
            }
          };
          const content = document.getElementById('review-content');
          if (content) {
            content.querySelectorAll('table').forEach(table => {
              if (table.parentElement?.classList.contains('review-table-scroll')) return;
              const wrapper = document.createElement('div');
              wrapper.className = 'review-table-scroll';
              table.parentNode.insertBefore(wrapper, table);
              wrapper.appendChild(table);
            });
          }
          document.querySelectorAll('.review-product-thumb').forEach(img => {
            const showFallback = () => {
              img.style.display = 'none';
              const fallback = img.nextElementSibling;
              if (fallback) fallback.style.display = 'flex';
            };
            if (!img.getAttribute('src')) {
              showFallback();
            } else {
              img.addEventListener('error', showFallback, { once: true });
            }
          });
          document.addEventListener('click', event => {
            const productBtn = event.target.closest('.review-product-btn');
            if (productBtn) {
              event.preventDefault();
              window.kmpJsBridge?.callNative(
                'reviewProductClicked',
                JSON.stringify({ productId: productBtn.dataset.productId || '' }),
                null
              );
              return;
            }
            const image = event.target.closest('#review-content img');
            if (image) {
              event.preventDefault();
              window.kmpJsBridge?.callNative(
                'reviewImageClicked',
                JSON.stringify({ src: image.currentSrc || image.src }),
                null
              );
              return;
            }
            const link = event.target.closest('#review-content a');
            if (link) {
              event.preventDefault();
              window.kmpJsBridge?.callNative(
                'reviewLinkClicked',
                JSON.stringify({ href: link.href }),
                null
              );
            }
          });
        </script>
      </body>
    </html>
    """.trimIndent()
}

private fun escapeHtmlText(text: String): String = buildString(text.length) {
    text.forEach { ch ->
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(ch)
        }
    }
}

private fun escapeHtmlAttr(text: String): String = escapeHtmlText(text)