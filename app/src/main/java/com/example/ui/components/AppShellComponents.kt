package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.AssignmentLate
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.AppRoute
import com.example.ui.theme.MouseLabSpacing

enum class WindowSizeTier {
    Compact,   // < 600.dp (Mobile)
    Medium,    // 600.dp .. 1199.dp (Tablet)
    Expanded   // >= 1200.dp (Desktop / Large Tablet)
}

fun windowSizeTierForWidth(widthDp: Dp): WindowSizeTier = when {
    widthDp < 600.dp -> WindowSizeTier.Compact
    widthDp < 1200.dp -> WindowSizeTier.Medium
    else -> WindowSizeTier.Expanded
}

data class NavRouteSpec(
    val route: AppRoute,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector
)

data class NavGroupSpec(
    val title: String,
    val items: List<NavRouteSpec>
)

val ALL_NAV_GROUPS: List<NavGroupSpec> = listOf(
    NavGroupSpec(
        title = "工作台",
        items = listOf(
            NavRouteSpec(AppRoute.OVERVIEW, "科研工作台", "工作台", Icons.Rounded.Home)
        )
    ),
    NavGroupSpec(
        title = "小鼠管理",
        items = listOf(
            NavRouteSpec(AppRoute.DASHBOARD, "小鼠群体大盘", "群体大盘", Icons.Rounded.Dashboard),
            NavRouteSpec(AppRoute.BOARD, "笼位管理", "笼位管理", Icons.Rounded.GridView),
            NavRouteSpec(AppRoute.INCOMPLETE, "待补全档案", "待补全", Icons.Rounded.AssignmentLate)
        )
    ),
    NavGroupSpec(
        title = "繁育管理",
        items = listOf(
            NavRouteSpec(AppRoute.LITTERS, "窝号管理", "窝号管理", Icons.Rounded.ChildCare),
            NavRouteSpec(AppRoute.WEANING, "剪尾离乳", "剪尾离乳", Icons.Rounded.CheckCircle),
            NavRouteSpec(AppRoute.CAGE_CHANGE, "每周换笼周单", "换笼周单", Icons.AutoMirrored.Rounded.Assignment)
        )
    ),
    NavGroupSpec(
        title = "实验与系统",
        items = listOf(
            NavRouteSpec(AppRoute.GENOTYPING, "基因鉴定", "基因鉴定", Icons.Rounded.Biotech),
            NavRouteSpec(AppRoute.ZONES, "园区屏障与笼架管理", "园区屏障", Icons.Rounded.Domain),
            NavRouteSpec(AppRoute.AUDIT, "变动审计日志", "变动审计", Icons.Rounded.History)
        )
    )
)

data class MobileBottomNavEntry(
    val label: String,
    val icon: ImageVector,
    val route: AppRoute?,
    val testTag: String
)

val MOBILE_BOTTOM_ENTRIES: List<MobileBottomNavEntry> = listOf(
    MobileBottomNavEntry("首页", Icons.Rounded.Home, AppRoute.OVERVIEW, "bottom_nav_overview"),
    MobileBottomNavEntry("小鼠", Icons.Rounded.Dashboard, AppRoute.DASHBOARD, "bottom_nav_dashboard"),
    MobileBottomNavEntry("笼位", Icons.Rounded.GridView, AppRoute.BOARD, "bottom_nav_board"),
    MobileBottomNavEntry("鉴定", Icons.Rounded.Biotech, AppRoute.GENOTYPING, "bottom_nav_genotyping"),
    MobileBottomNavEntry("更多", Icons.Rounded.Menu, null, "bottom_nav_more")
)

fun isMobileMoreSelected(currentRoute: AppRoute, showMoreSheet: Boolean): Boolean =
    showMoreSheet || MOBILE_BOTTOM_ENTRIES.none { it.route == currentRoute }

@Composable
fun MouseLabBottomNavigationBar(
    currentRoute: AppRoute,
    showMoreSheet: Boolean,
    incompleteCount: Int,
    onNavigate: (AppRoute) -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moreSelected = isMobileMoreSelected(currentRoute, showMoreSheet)
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            MOBILE_BOTTOM_ENTRIES.forEach { entry ->
                val isMoreEntry = entry.route == null
                val selected = if (isMoreEntry) {
                    moreSelected
                } else {
                    !showMoreSheet && currentRoute == entry.route
                }
                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (isMoreEntry) {
                            onOpenMore()
                        } else {
                            onNavigate(entry.route)
                        }
                    },
                    icon = {
                        if (isMoreEntry && incompleteCount > 0) {
                            BadgedBox(badge = { Badge { Text("$incompleteCount") } }) {
                                Icon(entry.icon, contentDescription = entry.label)
                            }
                        } else {
                            Icon(entry.icon, contentDescription = entry.label)
                        }
                    },
                    label = {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(entry.testTag)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreRoutesBottomSheet(
    currentRoute: AppRoute,
    incompleteCount: Int,
    onSelectRoute: (AppRoute) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("more_routes_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MouseLabSpacing.sm)
                .padding(bottom = MouseLabSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.xxs)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = MouseLabSpacing.sm, end = MouseLabSpacing.xxs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "更多功能",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭更多功能面板")
                }
            }

            ALL_NAV_GROUPS.forEach { group ->
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                )
                group.items.forEach { item ->
                    val selected = currentRoute == item.route
                    val badgeCount = if (item.route == AppRoute.INCOMPLETE) incompleteCount else 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable {
                                onSelectRoute(item.route)
                                onDismiss()
                            }
                            .padding(horizontal = MouseLabSpacing.md)
                            .testTag("more_nav_${item.route.route}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.md)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (badgeCount > 0) {
                            MouseLabStatusChip(
                                text = "$badgeCount",
                                tone = StatusTone.Warning,
                                showDot = false
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
