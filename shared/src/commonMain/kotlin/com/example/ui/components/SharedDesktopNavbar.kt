package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class SharedNavTab {
    CATALOG, COMPARE, SMART_CREATE, REVIEWS, DATA_BACKUP
}

@Composable
fun SharedDesktopNavbar(
    activeTab: SharedNavTab,
    onTabSelected: (SharedNavTab) -> Unit,
    productCount: Int,
    compareCount: Int,
    reviewCount: Int,
    onAddProductClick: () -> Unit,
    fontScalePercent: Int = 100,
    onFontScaleChange: (Int) -> Unit = {},
    isCreatingProduct: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 1050.dp
            val isUltraCompact = maxWidth < 850.dp
            val isMobile = maxWidth < 720.dp
            val vertPadding = if (isNarrow) 5.dp else 10.dp
            val horizPadding = if (isNarrow) 12.dp else 20.dp

            if (isMobile) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrandHeader(
                            isNarrow = true,
                            isUltraCompact = true,
                            isMobile = true,
                            onClick = { onTabSelected(SharedNavTab.CATALOG) }
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                            ) {
                                IconButton(
                                    onClick = { onFontScaleChange((fontScalePercent - 10).coerceAtLeast(70)) },
                                    modifier = Modifier.size(24.dp),
                                    enabled = fontScalePercent > 70
                                ) {
                                    Text(
                                        "A-",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (fontScalePercent > 70) Color(0xFF334155) else Color(0xFF94A3B8)
                                    )
                                }
                                Text(
                                    text = "$fontScalePercent%",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier
                                        .clickable { onFontScaleChange(100) }
                                        .padding(horizontal = 2.dp)
                                )
                                IconButton(
                                    onClick = { onFontScaleChange((fontScalePercent + 10).coerceAtMost(160)) },
                                    modifier = Modifier.size(24.dp),
                                    enabled = fontScalePercent < 160
                                ) {
                                    Text(
                                        "A+",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (fontScalePercent < 160) Color(0xFF334155) else Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MobileNavPill("Catalog", Icons.Default.Home, activeTab == SharedNavTab.CATALOG) {
                            onTabSelected(SharedNavTab.CATALOG)
                        }
                        MobileNavPill("Compare", Icons.Default.Compare, activeTab == SharedNavTab.COMPARE) {
                            onTabSelected(SharedNavTab.COMPARE)
                        }
                        MobileNavPill("Smart Create", Icons.Default.AutoAwesome, activeTab == SharedNavTab.SMART_CREATE, dark = true) {
                            onTabSelected(SharedNavTab.SMART_CREATE)
                        }
                        MobileNavPill("Add Product", Icons.Default.Add, isCreatingProduct) {
                            onAddProductClick()
                        }
                        MobileNavPill("Reviews ($reviewCount)", Icons.Default.Star, activeTab == SharedNavTab.REVIEWS) {
                            onTabSelected(SharedNavTab.REVIEWS)
                        }
                        MobileNavPill("Data Backup", Icons.Default.Backup, activeTab == SharedNavTab.DATA_BACKUP, dark = true) {
                            onTabSelected(SharedNavTab.DATA_BACKUP)
                        }
                    }
                }
            } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizPadding, vertical = vertPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ---- Brand ----
                BrandHeader(
                    isNarrow = isNarrow,
                    isUltraCompact = isUltraCompact,
                    onClick = { onTabSelected(SharedNavTab.CATALOG) }
                )

                // ---- Tab Row ----
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier
                        .padding(horizontal = if (isNarrow) 4.dp else 8.dp)
                        .weight(1f, fill = false)
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 2.dp else 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NavTabItem(
                            label = "Catalog",
                            icon = Icons.Default.Home,
                            badgeCount = if (productCount > 0) productCount else null,
                            isSelected = activeTab == SharedNavTab.CATALOG,
                            isCompact = isNarrow,
                            onClick = { onTabSelected(SharedNavTab.CATALOG) }
                        )
                        NavTabItem(
                            label = "Compare",
                            icon = Icons.Default.Compare,
                            badgeCount = if (compareCount > 0) compareCount else null,
                            isSelected = activeTab == SharedNavTab.COMPARE,
                            isCompact = isNarrow,
                            onClick = { onTabSelected(SharedNavTab.COMPARE) }
                        )
                        // Smart Create — amber accent pill
                        val isSmartCreate = activeTab == SharedNavTab.SMART_CREATE
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (isSmartCreate) Color(0xFF0F172A) else Color(0xFFFEF3C7),
                            shadowElevation = if (isSmartCreate) 1.dp else 0.dp,
                            modifier = Modifier.clickable { onTabSelected(SharedNavTab.SMART_CREATE) }
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (isNarrow) 8.dp else 12.dp,
                                    vertical = if (isNarrow) 4.dp else 6.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (isSmartCreate) Color(0xFFFBBF24) else Color(0xFFD97706),
                                    modifier = Modifier.size(if (isNarrow) 13.dp else 15.dp)
                                )
                                Text(
                                    "Smart Create",
                                    fontSize = if (isNarrow) 11.sp else 12.sp,
                                    fontWeight = if (isSmartCreate) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSmartCreate) Color.White else Color(0xFF92400E)
                                )
                            }
                        }
                        NavTabItem(
                            label = "Reviews",
                            icon = Icons.Default.Star,
                            badgeCount = if (reviewCount > 0) reviewCount else null,
                            isSelected = activeTab == SharedNavTab.REVIEWS,
                            isCompact = isNarrow,
                            onClick = { onTabSelected(SharedNavTab.REVIEWS) }
                        )
                        NavTabItem(
                            label = if (isNarrow) "Backup" else "Data & Backup",
                            icon = Icons.Default.Backup,
                            isSelected = activeTab == SharedNavTab.DATA_BACKUP,
                            isCompact = isNarrow,
                            onClick = { onTabSelected(SharedNavTab.DATA_BACKUP) }
                        )
                    }
                }

                // ---- Actions ----
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 4.dp else 8.dp)
                ) {
                    // Global Font Size Stepper [- 100% +]
                    var showFontMenu by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.height(if (isNarrow) 32.dp else 36.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        ) {
                            IconButton(
                                onClick = { onFontScaleChange((fontScalePercent - 5).coerceAtLeast(70)) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = "Font size down",
                                    modifier = Modifier.size(13.dp),
                                    tint = Color(0xFF334155)
                                )
                            }
                            Box {
                                Text(
                                    text = "$fontScalePercent%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier
                                        .clickable { showFontMenu = true }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                DropdownMenu(
                                    expanded = showFontMenu,
                                    onDismissRequest = { showFontMenu = false }
                                ) {
                                    listOf(80, 90, 100, 112, 120, 130, 150).forEach { preset ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (preset == 100) "$preset% (Default)" else "$preset%",
                                                    fontWeight = if (preset == fontScalePercent) FontWeight.Bold else FontWeight.Normal,
                                                    fontSize = 12.sp,
                                                    color = if (preset == fontScalePercent) Color(0xFF4F46E5) else Color(0xFF1E293B)
                                                )
                                            },
                                            onClick = {
                                                onFontScaleChange(preset)
                                                showFontMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onFontScaleChange((fontScalePercent + 5).coerceAtMost(160)) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Font size up",
                                    modifier = Modifier.size(13.dp),
                                    tint = Color(0xFF334155)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onAddProductClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(
                            horizontal = if (isNarrow) 8.dp else 12.dp,
                            vertical = if (isNarrow) 4.dp else 6.dp
                        ),
                        modifier = Modifier.height(if (isNarrow) 32.dp else 36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(if (isNarrow) 14.dp else 16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            if (isNarrow) "Add" else "+ Add Product",
                            fontSize = if (isNarrow) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun BrandHeader(
    isNarrow: Boolean,
    isUltraCompact: Boolean,
    isMobile: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 6.dp else 10.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF4F46E5),
            modifier = Modifier.size(if (isNarrow) 30.dp else 36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Compare,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (isNarrow) 18.dp else 22.dp)
                )
            }
        }
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    "ProductCompare",
                    fontWeight = FontWeight.Black,
                    fontSize = if (isNarrow) 14.sp else 16.sp,
                    color = Color(0xFF0F172A)
                )
                if (!isUltraCompact || isMobile) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Text(
                            if (isMobile) "Live" else "KMP",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2563EB),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            if (!isNarrow) {
                Text(
                    "Side-by-side consumer tech benchmark",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
    }
}

@Composable
private fun MobileNavPill(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    dark: Boolean = false,
    onClick: () -> Unit
) {
    val selectedColor = if (dark) Color(0xFF0F172A) else Color(0xFF4F46E5)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) selectedColor else Color.White,
        border = if (isSelected) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    isSelected && dark -> Color(0xFFFBBF24)
                    isSelected -> Color.White
                    icon == Icons.Default.AutoAwesome -> Color(0xFFD97706)
                    else -> Color(0xFF475569)
                },
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) Color.White else Color(0xFF334155),
                maxLines = 1
            )
        }
    }
}

@Composable
fun SharedMobileBottomBar(
    activeTab: SharedNavTab,
    productCount: Int,
    compareCount: Int,
    reviewCount: Int,
    onTabSelected: (SharedNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = Color.White,
        tonalElevation = 8.dp
    ) {
        MobileBottomNavItem(
            label = "Catalog",
            icon = Icons.Default.Home,
            selected = activeTab == SharedNavTab.CATALOG,
            badgeCount = productCount,
            onClick = { onTabSelected(SharedNavTab.CATALOG) }
        )
        MobileBottomNavItem(
            label = "Compare",
            icon = Icons.Default.Compare,
            selected = activeTab == SharedNavTab.COMPARE,
            badgeCount = compareCount,
            onClick = { onTabSelected(SharedNavTab.COMPARE) }
        )
        MobileBottomNavItem(
            label = "Smart Create",
            icon = Icons.Default.AutoAwesome,
            selected = activeTab == SharedNavTab.SMART_CREATE,
            onClick = { onTabSelected(SharedNavTab.SMART_CREATE) }
        )
        MobileBottomNavItem(
            label = "Reviews",
            icon = Icons.Default.Star,
            selected = activeTab == SharedNavTab.REVIEWS,
            badgeCount = reviewCount,
            onClick = { onTabSelected(SharedNavTab.REVIEWS) }
        )
        MobileBottomNavItem(
            label = "Backup",
            icon = Icons.Default.Backup,
            selected = activeTab == SharedNavTab.DATA_BACKUP,
            onClick = { onTabSelected(SharedNavTab.DATA_BACKUP) }
        )
    }
}

@Composable
private fun RowScope.MobileBottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int? = null,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            if (badgeCount != null && badgeCount > 0) {
                BadgedBox(badge = { Badge { Text("$badgeCount") } }) {
                    Icon(icon, contentDescription = label)
                }
            } else {
                Icon(icon, contentDescription = label)
            }
        },
        label = { Text(label, maxLines = 1) },
        alwaysShowLabel = true
    )
}

@Composable
private fun NavTabItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    badgeCount: Int? = null,
    isCompact: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (isSelected) Color.White else Color.Transparent,
        shadowElevation = if (isSelected) 1.dp else 0.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (isCompact) 8.dp else 12.dp,
                vertical = if (isCompact) 4.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color(0xFF4F46E5) else Color(0xFF64748B),
                modifier = Modifier.size(if (isCompact) 13.dp else 15.dp)
            )
            Text(
                text = label,
                fontSize = if (isCompact) 11.sp else 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) Color(0xFF0F172A) else Color(0xFF64748B)
            )
            if (badgeCount != null) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) Color(0xFF4F46E5) else Color(0xFF94A3B8),
                    modifier = Modifier.padding(start = 2.dp)
                ) {
                    Text(
                        text = "$badgeCount",
                        fontSize = if (isCompact) 9.sp else 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
