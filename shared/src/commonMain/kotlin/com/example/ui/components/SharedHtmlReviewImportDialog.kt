package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.example.model.PictureItem
import com.example.model.ProductItem
import com.example.model.resolveSharedImageModel

data class SharedImportedReviewDraft(
    val id: String = "draft_" + kotlin.random.Random.nextLong(100000000, 999999999),
    var title: String,
    var bodyHtml: String,
    val pictures: List<PictureItem>,
    val sourceName: String,
    var assignedProductId: String? = null,
    var rating: Int = 5,
    var authorName: String = "UpNote Reviewer"
) {
    val wordCount: Int
        get() = sharedHtmlToPlainText(bodyHtml)
            .split(Regex("\\s+"))
            .count { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedHtmlReviewImportDialog(
    drafts: List<SharedImportedReviewDraft>,
    products: List<ProductItem>,
    onConfirmImport: (List<SharedImportedReviewDraft>) -> Unit,
    onDismiss: () -> Unit
) {
    var editableDrafts by remember(drafts) { mutableStateOf(drafts) }
    var selectedDraftIds by remember(drafts) { mutableStateOf(drafts.map { it.id }.toSet()) }

    var previewingDraft by remember { mutableStateOf<SharedImportedReviewDraft?>(null) }
    var lightboxImages by remember { mutableStateOf<List<PictureItem>?>(null) }
    var lightboxInitialIndex by remember { mutableIntStateOf(0) }

    val totalImages = remember(editableDrafts) {
        editableDrafts.sumOf { it.pictures.size }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF8FAFC)
        ) {
            Scaffold(
                topBar = {
                    Surface(
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color(0xFF0F172A)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFEEF2FF),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.FolderSpecial,
                                            contentDescription = null,
                                            tint = Color(0xFF4F46E5),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Import UpNote Reviews",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = "Found ${editableDrafts.size} note(s) • $totalImages picture(s)",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(editableDrafts, key = { _, draft -> draft.id }) { index, draft ->
                            val isChecked = draft.id in selectedDraftIds

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isChecked) Color(0xFFF8FAFC) else Color(0xFFF1F5F9)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isChecked) Color(0xFFCBD5E1) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    selectedDraftIds = if (checked) {
                                                        selectedDraftIds + draft.id
                                                    } else {
                                                        selectedDraftIds - draft.id
                                                    }
                                                }
                                            )
                                            Text(
                                                text = "Review #${index + 1}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF4F46E5)
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFE2E8F0)
                                            ) {
                                                Text(
                                                    text = draft.sourceName.take(24),
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF475569),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }

                                            if (draft.pictures.isNotEmpty()) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFDCFCE7)
                                                ) {
                                                    Text(
                                                        text = "📷 ${draft.pictures.size} pics",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF15803D),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = draft.title,
                                        onValueChange = { newTitle ->
                                            editableDrafts = editableDrafts.toMutableList().also { list ->
                                                list[index] = draft.copy(title = newTitle)
                                            }
                                        },
                                        label = { Text("Review Title") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )

                                    var productDropdownExpanded by remember { mutableStateOf(false) }
                                    val assignedProduct = products.find { it.id == draft.assignedProductId }

                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        OutlinedTextField(
                                            value = assignedProduct?.name ?: "— No Product Selected (Standalone) —",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Assign to Device / Product") },
                                            trailingIcon = {
                                                IconButton(onClick = { productDropdownExpanded = true }) {
                                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { productDropdownExpanded = true }
                                        )

                                        DropdownMenu(
                                            expanded = productDropdownExpanded,
                                            onDismissRequest = { productDropdownExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("— None (Standalone Review) —", color = Color.Gray) },
                                                onClick = {
                                                    editableDrafts = editableDrafts.toMutableList().also { list ->
                                                        list[index] = draft.copy(assignedProductId = null)
                                                    }
                                                    productDropdownExpanded = false
                                                }
                                            )
                                            products.forEach { prod ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Column {
                                                            Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                            Text(prod.brand, fontSize = 11.sp, color = Color.Gray)
                                                        }
                                                    },
                                                    onClick = {
                                                        editableDrafts = editableDrafts.toMutableList().also { list ->
                                                            list[index] = draft.copy(assignedProductId = prod.id)
                                                        }
                                                        productDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text("Rating:", fontSize = 11.sp, color = Color(0xFF64748B))
                                            (1..5).forEach { star ->
                                                val isFilled = star <= draft.rating
                                                Icon(
                                                    Icons.Default.Star,
                                                    contentDescription = "$star stars",
                                                    tint = if (isFilled) Color(0xFFF59E0B) else Color(0xFFCBD5E1),
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clickable {
                                                            editableDrafts = editableDrafts.toMutableList().also { list ->
                                                                list[index] = draft.copy(rating = star)
                                                            }
                                                        }
                                                )
                                            }
                                        }

                                        OutlinedTextField(
                                            value = draft.authorName,
                                            onValueChange = { newAuthor ->
                                                editableDrafts = editableDrafts.toMutableList().also { list ->
                                                    list[index] = draft.copy(authorName = newAuthor)
                                                }
                                            },
                                            label = { Text("Author", fontSize = 10.sp) },
                                            modifier = Modifier.width(130.dp),
                                            singleLine = true
                                        )
                                    }

                                    if (draft.pictures.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "Attached Pictures (${draft.pictures.size}):",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF64748B)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                draft.pictures.forEachIndexed { pIdx, pic ->
                                                    AsyncImage(
                                                        model = resolveSharedImageModel(pic.url, pic.name),
                                                        contentDescription = pic.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(54.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color(0xFFF8FAFC))
                                                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                                                            .padding(2.dp)
                                                            .clickable {
                                                                lightboxImages = draft.pictures
                                                                lightboxInitialIndex = pIdx
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val cleanExcerpt = remember(draft.bodyHtml) {
                                        sharedHtmlToPlainText(draft.bodyHtml).take(140)
                                    }

                                    if (cleanExcerpt.isNotBlank()) {
                                        Text(
                                            text = cleanExcerpt + (if (cleanExcerpt.length >= 140) "..." else ""),
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569),
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = { previewingDraft = draft },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFEEF2FF),
                                            contentColor = Color(0xFF4F46E5)
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Preview Note & Photos (${draft.pictures.size}📷, ${draft.wordCount}w)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    Spacer(Modifier.height(14.dp))

                    val readyToImportCount = editableDrafts.count { it.id in selectedDraftIds }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = Color(0xFF64748B))
                        }

                        Button(
                            onClick = {
                                val selected = editableDrafts.filter { it.id in selectedDraftIds }
                                onConfirmImport(selected)
                            },
                            enabled = readyToImportCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (readyToImportCount == 1) "Import 1 Review" else "Import All ($readyToImportCount Reviews)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    previewingDraft?.let { draft ->
        Dialog(
            onDismissRequest = { previewingDraft = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(color = Color.White, border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { previewingDraft = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF0F172A))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draft.title.ifBlank { "Untitled Note" }, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Preview Note • ${draft.pictures.size} picture(s)", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            IconButton(onClick = { previewingDraft = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                            }
                        }
                    }
                    SharedReviewHtmlView(
                        html = draft.bodyHtml,
                        header = SharedReviewHeaderData(
                            reviewNumber = 1,
                            title = draft.title,
                            rating = draft.rating,
                            authorName = draft.authorName,
                            createdDate = "Preview"
                        ),
                        onImageClick = { clickedUrl ->
                            val foundIdx = draft.pictures.indexOfFirst { it.url == clickedUrl || it.name == clickedUrl.substringAfterLast('/') }
                            if (foundIdx != -1) {
                                lightboxImages = draft.pictures
                                lightboxInitialIndex = foundIdx
                            } else {
                                lightboxImages = listOf(PictureItem("prev_img", clickedUrl.substringAfterLast('/'), clickedUrl))
                                lightboxInitialIndex = 0
                            }
                        },
                        pictures = draft.pictures,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }
    }

    lightboxImages?.let { images ->
        SharedFullScreenPhotoLightbox(
            images = images,
            initialIndex = lightboxInitialIndex,
            onDismiss = { lightboxImages = null }
        )
    }
}
