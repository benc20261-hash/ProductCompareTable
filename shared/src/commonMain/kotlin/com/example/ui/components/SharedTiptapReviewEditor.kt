package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CrossPlatformBackupManager
import com.example.data.readPickedFileBytes
import com.example.model.PictureItem
import com.example.model.ProductItem
import com.example.model.ReviewItem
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
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerMode
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.coroutines.resume
import okio.IOException

private val reviewEditorColors = listOf(
    "#0f172a", "#dc2626", "#ea580c", "#ca8a04", "#16a34a", "#2563eb", "#7c3aed", "#db2777"
)

@Serializable
private data class SelectionChangedMessage(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val link: Boolean = false,
    val bulletList: Boolean = false,
    val orderedList: Boolean = false,
    val blockquote: Boolean = false,
    val heading1: Boolean = false,
    val heading2: Boolean = false,
    val heading3: Boolean = false,
    val imageSelected: Boolean = false,
    val tableSelected: Boolean = false
)

@Serializable
private data class ReviewImageOpenMessage(val src: String)

@Serializable
private data class LinkContextPayload(
    val href: String = "",
    val title: String = ""
)

@Serializable
private data class LinkCommandPayload(
    val href: String,
    val title: String = ""
)

private enum class EditorSecondaryToolbarTab {
    COLOR,
    HIGHLIGHT,
    TABLE
}

private class ReviewEditorMessageHandler<T>(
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

@OptIn(ExperimentalEncodingApi::class)
@Composable
fun SharedTiptapReviewEditor(
    existingReview: ReviewItem?,
    products: List<ProductItem>,
    nextReviewNumber: Int,
    preselectedProductId: String?,
    onSave: (ReviewItem) -> Unit,
    onOpenImage: (List<PictureItem>, Int) -> Unit,
    isImageLightboxOpen: Boolean = false,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val platformInfo = remember { getPlatformInfo() }
    val isAndroid = platformInfo.isAndroid
    val isMobile = platformInfo.isMobile
    val isDesktop = platformInfo.isDesktop
    var title by remember(existingReview?.id) { mutableStateOf(existingReview?.title.orEmpty()) }
    var author by remember(existingReview?.id) { mutableStateOf(existingReview?.authorName ?: "Verified Reviewer") }
    var rating by remember(existingReview?.id) { mutableIntStateOf(existingReview?.rating ?: 5) }
    var zoomPercent by remember(existingReview?.id) { mutableIntStateOf(100) }
    var productId by remember(existingReview?.id, preselectedProductId) {
        mutableStateOf(existingReview?.productIds?.firstOrNull() ?: preselectedProductId ?: products.firstOrNull()?.id)
    }
    var editorPage by remember(existingReview?.id) { mutableStateOf<String?>(null) }
    var editorReady by remember(existingReview?.id) { mutableStateOf(false) }
    var htmlAssetMappings by remember(existingReview?.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selection by remember(existingReview?.id) { mutableStateOf(SelectionChangedMessage()) }
    var activeSecondaryTab by remember(existingReview?.id) { mutableStateOf(EditorSecondaryToolbarTab.COLOR) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var linkTitle by remember { mutableStateOf("") }
    var linkValue by remember { mutableStateOf("") }
    var linkDialogError by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var selectedProductMenu by remember { mutableStateOf(false) }
    var nativeWebView by remember(existingReview?.id) { mutableStateOf<NativeWebView?>(null) }
    var webViewAttachTrigger by remember(existingReview?.id) { mutableIntStateOf(0) }

    val editorAssets = rememberReviewEditorAssets()
    val scope = rememberCoroutineScope()
    val navigator = rememberWebViewNavigator()
    val bridge = rememberWebViewJsBridge(navigator)
    val webViewState = editorPage?.let { page ->
        rememberWebViewStateWithHTMLData(page, baseUrl = "https://review.local/")
    }
    val updatedZoomPercent by rememberUpdatedState(zoomPercent)
    val updatedSelection by rememberUpdatedState<(SelectionChangedMessage) -> Unit>({ selection = it })
    val updatedOpenImage by rememberUpdatedState(onOpenImage)
    val updatedImageMappings by rememberUpdatedState(htmlAssetMappings)

    fun evaluateEditorJs(script: String, onResult: ((String) -> Unit)? = null) {
        if (!evaluateNativeWebViewJavaScript(nativeWebView, script, onResult)) {
            navigator.evaluateJavaScript(script, onResult)
        }
    }

    val imagePicker = rememberFilePickerLauncher(
        type = PickerType.Image,
        mode = PickerMode.Multiple()
    ) { files ->
        files?.forEach { file ->
            scope.launch {
                try {
                    val bytes = readPickedFileBytes(file)
                    val picture = CrossPlatformBackupManager.savePictureBytesToStorage(bytes, file.name)
                    val mime = when (file.name.substringAfterLast('.', "").lowercase()) {
                        "png" -> "image/png"
                        "gif" -> "image/gif"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val dataUrl = "data:$mime;base64,${Base64.encode(bytes)}"
                    htmlAssetMappings = htmlAssetMappings + (dataUrl to localFileUrl(picture.url))
                    evaluateEditorJs(
                        "window.insertReviewImage?.(${Json.encodeToString(dataUrl)}, ${Json.encodeToString(file.name)})"
                    )
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    importError = "Could not insert image: ${error.message ?: "unable to read selected file"}"
                }
            }
        }
    }

    LaunchedEffect(existingReview?.id, editorAssets) {
        val assets = editorAssets ?: return@LaunchedEffect
        editorReady = false
        val sourceHtml = existingReview?.body ?: "<p></p>"
        val (prepared, page) = withContext(Dispatchers.Default) {
            val prepared = prepareReviewHtmlForEditor(sourceHtml, existingReview?.pictures.orEmpty())
            prepared to buildReviewEditorPage(
                js = assets.javascript,
                css = assets.stylesheet,
                html = prepared.html,
                initialZoomPercent = zoomPercent,
                isDesktop = isDesktop
            )
        }
        htmlAssetMappings = prepared.dataUrlToLocalUrl
        editorPage = page
    }

    LaunchedEffect(bridge, webViewState != null) {
        if (webViewState == null) return@LaunchedEffect
        bridge.register(ReviewEditorMessageHandler("reviewSelectionChanged", SelectionChangedMessage.serializer()) {
            updatedSelection(it)
        })
        bridge.register(ReviewEditorMessageHandler("reviewImageOpen", ReviewImageOpenMessage.serializer()) {
            val src = it.src
            val savedImages = existingReview?.pictures.orEmpty()
            val localSrc = updatedImageMappings[src] ?: src
            val matchedIndex = savedImages.indexOfFirst { picture ->
                picture.url == localSrc || picture.url.substringAfterLast('/') == localSrc.substringAfterLast('/')
            }
            val images = savedImages + updatedImageMappings.map { (dataUrl, localUrl) ->
                PictureItem(
                    id = dataUrl.hashCode().toString(),
                    name = localUrl.substringAfterLast('/'),
                    url = localUrl
                )
            }
            if (matchedIndex >= 0) {
                updatedOpenImage(images, matchedIndex)
            } else {
                val addedIndex = images.indexOfFirst { it.url == localSrc }
                updatedOpenImage(images.ifEmpty {
                    listOf(PictureItem(id = "review-image", name = src.substringAfter('/'), url = src))
                }, addedIndex.coerceAtLeast(0))
            }
        })
    }

    LaunchedEffect(webViewState) {
        val state = webViewState ?: return@LaunchedEffect
        snapshotFlow { state.loadingState }.first { it == LoadingState.Finished }
        webViewAttachTrigger++
        repeat(15) {
            val result = withTimeoutOrNull(500) {
                suspendCancellableCoroutine { continuation ->
                    evaluateEditorJs(
                        "(typeof window.reviewEditorCommand === 'function' ? (window.setReviewEditorZoom?.($updatedZoomPercent), 'ready') : 'not-ready')"
                    ) { value ->
                        if (continuation.isActive) continuation.resume(value)
                    }
                }
            }.orEmpty()
            if (result.contains("ready", ignoreCase = true) || result.contains("function")) {
                editorReady = true
                return@LaunchedEffect
            }
            delay(100)
        }
        // Fallback: mark ready after load finished
        editorReady = true
    }

    LaunchedEffect(zoomPercent) {
        evaluateEditorJs(
            "typeof window.setReviewEditorZoom === 'function' ? window.setReviewEditorZoom($zoomPercent) : null"
        )
    }

    LaunchedEffect(selection.tableSelected) {
        if (selection.tableSelected) {
            activeSecondaryTab = EditorSecondaryToolbarTab.TABLE
        }
    }

    fun command(name: String, value: String? = null) {
        val js = if (value == null) {
            "typeof window.reviewEditorCommand === 'function' ? window.reviewEditorCommand(${Json.encodeToString(name)}) : false"
        } else {
            "typeof window.reviewEditorCommand === 'function' ? window.reviewEditorCommand(${Json.encodeToString(name)}, ${Json.encodeToString(value)}) : false"
        }
        evaluateEditorJs(js)
        requestWebViewFocus(nativeWebView)
    }

    val selectedProduct = products.firstOrNull { it.id == productId }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val isToolbarDocked = isMobile && isImeVisible
    val contentModifier = if (isMobile) {
        modifier.fillMaxSize().background(Color(0xFFF1F5F9)).imePadding()
    } else {
        modifier.fillMaxSize().background(Color(0xFFF1F5F9))
    }

    Column(contentModifier) {
        Surface(color = Color.White, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF1E293B))
                }
                Text(
                    text = if (existingReview != null) "Edit Review" else "Write Review",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    (1..5).forEach { star ->
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "$star stars",
                            tint = if (star <= rating) Color(0xFFF59E0B) else Color(0xFFE2E8F0),
                            modifier = Modifier.size(17.dp).clickable { rating = star }
                        )
                    }
                }
                Button(
                    onClick = {
                        val getHtmlJs = if (isAndroid) {
                            "window.getReviewHtml()"
                        } else {
                            "JSON.stringify(window.getReviewHtml())"
                        }
                        evaluateEditorJs(getHtmlJs) { result ->
                            val currentHtml = try {
                                decodeEvaluatedHtmlResult(result)
                            } catch (_: kotlinx.serialization.SerializationException) {
                                importError = "The review editor did not return valid content. Please try saving again."
                                return@evaluateEditorJs
                            }
                            scope.launch {
                                val persisted = try {
                                    withContext(Dispatchers.Default) {
                                        persistReviewHtmlFromEditor(
                                            currentHtml,
                                            htmlAssetMappings,
                                            existingReview?.pictures.orEmpty()
                                        )
                                    }
                                } catch (error: IOException) {
                                    importError = "Could not save review images: ${error.message ?: "storage is unavailable"}"
                                    return@launch
                                } catch (error: IllegalStateException) {
                                    importError = "Could not save an embedded review image. Please reinsert the image and try again."
                                    return@launch
                                }
                                if (persisted.html.contains("data:image/", ignoreCase = true)) {
                                    importError = "A review image could not be stored. Please reinsert it and try again."
                                    return@launch
                                }
                                onSave(
                                    ReviewItem(
                                        id = existingReview?.id ?: "rev_${kotlin.random.Random.nextLong(100000000, 999999999)}",
                                        reviewNumber = existingReview?.reviewNumber ?: nextReviewNumber,
                                        title = title.trim().ifBlank { "Review #$nextReviewNumber" },
                                        body = persisted.html,
                                        authorName = author.trim().ifBlank { "Verified Reviewer" },
                                        rating = rating,
                                        productIds = selectedProduct?.let { listOf(it.id) }.orEmpty(),
                                        productTitles = selectedProduct?.let { listOf(it.name) }.orEmpty(),
                                        pictures = persisted.pictures,
                                        createdTime = existingReview?.createdTime.orEmpty()
                                    )
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Save, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Save Review", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        val formattingToolbar: @Composable () -> Unit = {
            Surface(
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EditorToolbarTextButton("H1", selection.heading1) { command("heading1") }
                        EditorToolbarTextButton("H2", selection.heading2) { command("heading2") }
                        EditorToolbarTextButton("H3", selection.heading3) { command("heading3") }
                        ToolbarDivider()
                        EditorToolbarButton("B", "Bold", selection.bold, Icons.Default.FormatBold) { command("bold") }
                        EditorToolbarButton("I", "Italic", selection.italic, Icons.Default.FormatItalic) { command("italic") }
                        EditorToolbarButton("U", "Underline", selection.underline, Icons.Default.FormatUnderlined) { command("underline") }
                        EditorToolbarButton("S", "Strikethrough", selection.strike, Icons.Default.FormatStrikethrough) { command("strike") }
                        ToolbarDivider()
                        EditorToolbarButton("Color", "Text color", activeSecondaryTab == EditorSecondaryToolbarTab.COLOR, Icons.Default.FormatColorText) {
                            activeSecondaryTab = EditorSecondaryToolbarTab.COLOR
                        }
                        EditorToolbarButton("Highlight", "Highlight", activeSecondaryTab == EditorSecondaryToolbarTab.HIGHLIGHT, Icons.Default.FormatColorFill) {
                            activeSecondaryTab = EditorSecondaryToolbarTab.HIGHLIGHT
                        }
                        EditorToolbarButton("Bullets", "Bulleted list", selection.bulletList, Icons.AutoMirrored.Filled.FormatListBulleted) { command("bulletList") }
                        EditorToolbarButton("Numbered", "Numbered list", selection.orderedList, Icons.Default.FormatListNumbered) { command("orderedList") }
                        EditorToolbarButton("Quote", "Quote", selection.blockquote, Icons.Default.FormatQuote) { command("quote") }
                        ToolbarDivider()
                        EditorToolbarButton("Link", "Insert link", selection.link, Icons.Default.Link) {
                            val linkContextJs =
                                "typeof window.getReviewLinkContext === 'function' ? window.getReviewLinkContext() : '{\"href\":\"\",\"title\":\"\"}'"
                            evaluateEditorJs(linkContextJs) { rawContext ->
                                val decoded = runCatching {
                                    val jsonText = if (rawContext.trimStart().startsWith("\"")) {
                                        decodeEvaluatedHtmlResult(rawContext)
                                    } else {
                                        rawContext
                                    }
                                    Json.decodeFromString<LinkContextPayload>(jsonText)
                                }.getOrNull()
                                linkTitle = decoded?.title.orEmpty()
                                linkValue = decoded?.href.orEmpty()
                                linkDialogError = null
                                showLinkDialog = true
                            }
                        }
                        EditorToolbarButton("Table", "Table options", activeSecondaryTab == EditorSecondaryToolbarTab.TABLE || selection.tableSelected, Icons.Default.TableChart) {
                            activeSecondaryTab = EditorSecondaryToolbarTab.TABLE
                        }
                        EditorToolbarButton("Image", "Insert image", false, Icons.Default.AddPhotoAlternate) { imagePicker.launch() }
                        ToolbarDivider()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                IconButton(
                                    onClick = { zoomPercent = (zoomPercent - 10).coerceAtLeast(50) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(13.dp), tint = Color(0xFF334155))
                                }
                                Text(
                                    "$zoomPercent%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                IconButton(
                                    onClick = { zoomPercent = (zoomPercent + 10).coerceAtMost(200) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(13.dp), tint = Color(0xFF334155))
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE2E8F0)))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        when (activeSecondaryTab) {
                            EditorSecondaryToolbarTab.COLOR -> {
                                EditorOptionRow(
                                    title = "Text color",
                                    options = reviewEditorColors.map { editorColorName(it) to it }
                                ) { value ->
                                    command("color", value)
                                }
                            }
                            EditorSecondaryToolbarTab.HIGHLIGHT -> {
                                val highlights = listOf("#ffeb3b", "#a7f3d0", "#bfdbfe", "#fbcfe8")
                                EditorOptionRow(
                                    title = "Highlight",
                                    options = listOf("Yellow", "Mint", "Blue", "Pink").zip(highlights)
                                ) { value ->
                                    command("highlight", value)
                                }
                            }
                            EditorSecondaryToolbarTab.TABLE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Table", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                    EditorToolbarTextButton("Insert 2×2", false) { command("table", "2x2") }
                                    EditorToolbarTextButton("Insert 3×3", false) { command("table", "3x3") }
                                    if (selection.tableSelected) {
                                        EditorToolbarTextButton("Add row", false) { command("addRow") }
                                        EditorToolbarTextButton("Add column", false) { command("addColumn") }
                                        EditorToolbarTextButton("Delete row", false) { command("deleteRow") }
                                        EditorToolbarTextButton("Delete column", false) { command("deleteColumn") }
                                        EditorToolbarTextButton("Delete table", false) { command("deleteTable") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!isToolbarDocked) formattingToolbar()

        Surface(color = Color.White, border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.clickable { selectedProductMenu = true }.height(32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                selectedProduct?.name ?: "Select Product",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                modifier = Modifier.widthIn(max = 120.dp)
                            )
                            Text("▾", fontSize = 13.sp, color = Color(0xFF64748B))
                        }
                    }
                    DropdownMenu(expanded = selectedProductMenu, onDismissRequest = { selectedProductMenu = false }) {
                        products.forEach { product ->
                            DropdownMenuItem(
                                text = { Text(product.name) },
                                onClick = { productId = product.id; selectedProductMenu = false }
                            )
                        }
                    }
                }

                EditorMetadataField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Review title / report name...",
                    modifier = Modifier.weight(1f)
                )
                EditorMetadataField(
                    value = author,
                    onValueChange = { author = it },
                    placeholder = "Author",
                    modifier = Modifier.width(130.dp)
                )
            }
        }

        importError?.let { Text(it, color = Color(0xFFB91C1C), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }

        val hideWebView = isImageLightboxOpen || showLinkDialog || selectedProductMenu
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .clipToBounds()
                .background(Color.White)
                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
        ) {
            val html = editorPage
            if (html == null) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                val state = webViewState ?: return@Box
                state.webSettings.isJavaScriptEnabled = true
                state.webSettings.backgroundColor = Color.White
                state.webSettings.iOSWebSettings.scrollEnabled = true
                state.webSettings.iOSWebSettings.bounces = true
                WebView(
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (hideWebView) 0f else if (webViewAttachTrigger >= 0) 1f else 1f)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (hideWebView) {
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
        if (isToolbarDocked) formattingToolbar()
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = {
                linkDialogError = null
                showLinkDialog = false
            },
            title = { Text("Insert link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = linkTitle,
                        onValueChange = { linkTitle = it },
                        label = { Text("Link title / text (optional)") },
                        placeholder = { Text("Text to display") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = linkValue,
                        onValueChange = {
                            linkValue = it
                            linkDialogError = null
                        },
                        label = { Text("URL (https://…)") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        isError = linkDialogError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    linkDialogError?.let { errorMessage ->
                        Text(
                            text = errorMessage,
                            color = Color(0xFFB91C1C),
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val safeUrl = linkValue.trim()
                        if (safeUrl.startsWith("https://", ignoreCase = true) ||
                            safeUrl.startsWith("http://", ignoreCase = true) ||
                            safeUrl.startsWith("mailto:", ignoreCase = true)
                        ) {
                            val payload = Json.encodeToString(
                                LinkCommandPayload(
                                    href = safeUrl,
                                    title = linkTitle.trim()
                                )
                            )
                            command("link", payload)
                            linkDialogError = null
                            showLinkDialog = false
                        } else {
                            linkDialogError = "Enter a valid http, https, or mailto link."
                        }
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        command("link")
                        linkDialogError = null
                        showLinkDialog = false
                    }
                ) { Text("Remove link") }
            }
        )
    }
}

@Composable
private fun EditorOptionRow(
    title: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
        options.forEach { (label, value) ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.clickable { onSelect(value) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        Modifier.size(16.dp)
                            .background(parseEditorColor(value), CircleShape)
                            .border(1.dp, Color(0x33000000), CircleShape)
                    )
                    Text(label, fontSize = 11.sp, color = Color(0xFF334155))
                }
            }
        }
    }
}

private fun parseEditorColor(value: String): Color {
    val rgb = value.removePrefix("#").toLong(16)
    return Color(
        red = ((rgb shr 16) and 0xff).toFloat() / 255f,
        green = ((rgb shr 8) and 0xff).toFloat() / 255f,
        blue = (rgb and 0xff).toFloat() / 255f
    )
}

private fun editorColorName(value: String): String = when (value) {
    "#0f172a" -> "Slate"
    "#dc2626" -> "Red"
    "#ea580c" -> "Orange"
    "#ca8a04" -> "Amber"
    "#16a34a" -> "Green"
    "#2563eb" -> "Blue"
    "#7c3aed" -> "Violet"
    "#db2777" -> "Pink"
    else -> value
}

@Composable
private fun EditorToolbarTextButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color(0xFFEEF2FF) else Color.White,
        border = BorderStroke(1.dp, if (selected) Color(0xFF818CF8) else Color(0xFFCBD5E1)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
    }
}

@Composable
private fun ToolbarDivider() {
    Spacer(
        Modifier.width(1.dp).height(20.dp).background(Color(0xFFCBD5E1))
    )
}

@Composable
private fun EditorMetadataField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF0F172A)
        ),
        decorationBox = { innerTextField ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier.height(32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (value.isEmpty()) Text(placeholder, fontSize = 12.sp, color = Color(0xFF94A3B8), maxLines = 1)
                    innerTextField()
                }
            }
        },
        modifier = modifier
    )
}

@Composable
private fun EditorToolbarButton(
    label: String,
    description: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color(0xFFEEF2FF) else Color.White,
        border = BorderStroke(1.dp, if (selected) Color(0xFF818CF8) else Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(15.dp), tint = Color(0xFF334155))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
        }
    }
}

private fun buildReviewEditorPage(
    js: String,
    css: String,
    html: String,
    initialZoomPercent: Int,
    isDesktop: Boolean
): String {
    val initialHtmlJson = Json.encodeToString(html)
    val safeJavaScriptString = Json.encodeToString(initialHtmlJson)
    val safeEditorJs = js.replace("</script", "<\\/script", ignoreCase = true)
    val desktopCss = if (isDesktop) {
        """
        .review-document [data-resize-container] {
          max-width: 100%;
        }
        .review-document [data-resize-wrapper]:has(> img:not([style*="width"])) {
          width: 30%;
          max-width: 100%;
        }
        .review-document [data-resize-wrapper] > img:not([style*="width"]) {
          width: 100%;
          max-width: 100%;
          height: auto;
        }
        .review-document img:not([style*="width"]) {
          max-width: 100%;
          height: auto;
          content-visibility: auto;
          contain-intrinsic-size: 300px;
        }
        .review-document img {
          content-visibility: auto;
        }
        """.trimIndent()
    } else {
        ""
    }
    return """
        <!doctype html>
        <html lang="en">
          <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: http: https: file:; connect-src 'none';">
            <style>$css
            $desktopCss</style>
          </head>
          <body>
            <div id="editor"></div>
            <script>$safeEditorJs</script>
            <script>
              window.mountReviewEditor(JSON.parse($safeJavaScriptString));
              window.setReviewEditorZoom?.($initialZoomPercent);
            </script>
          </body>
        </html>
    """.trimIndent()
}
