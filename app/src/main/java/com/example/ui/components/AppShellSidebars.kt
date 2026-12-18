package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.AppRoute
import com.example.ui.theme.MouseLabSpacing

@Composable
fun GroupedNavigationRail(
    currentRoute: AppRoute,
    incompleteCount: Int,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxHeight()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .width(120.dp)
                .fillMaxHeight()
                .testTag("tablet_navigation_rail")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MouseLabSpacing.xs, vertical = MouseLabSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ALL_NAV_GROUPS.forEachIndexed { idx, group ->
                    if (idx > 0) {
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                    group.items.forEach { item ->
                        val selected = currentRoute == item.route
                        val badgeCount = if (item.route == AppRoute.INCOMPLETE) incompleteCount else 0
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onNavigate(item.route) }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                                .testTag("rail_nav_${item.route.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(32.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                if (badgeCount > 0) {
                                    BadgedBox(badge = { Badge { Text("$badgeCount") } }) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.label,
                                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
fun CollapsibleNavigationDrawer(
    currentRoute: AppRoute,
    expanded: Boolean,
    incompleteCount: Int,
    onToggleExpanded: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val drawerWidth by animateDpAsState(
        targetValue = if (expanded) 248.dp else 80.dp,
        label = "desktop_drawer_width"
    )
    Row(modifier = modifier.fillMaxHeight()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .testTag(if (expanded) "desktop_drawer_expanded" else "desktop_drawer_collapsed")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(MouseLabSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (expanded) Arrangement.End else Arrangement.Center
                ) {
                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.testTag("desktop_drawer_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.AutoMirrored.Rounded.MenuOpen else Icons.Rounded.Menu,
                            contentDescription = if (expanded) "收窄导航栏" else "展开导航栏",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ALL_NAV_GROUPS.forEachIndexed { idx, group ->
                    if (idx > 0) {
                        if (expanded) {
                            Spacer(Modifier.height(MouseLabSpacing.xs))
                        } else {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier
                                    .padding(vertical = 6.dp)
                                    .width(32.dp)
                            )
                        }
                    }
                    if (expanded) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    group.items.forEach { item ->
                        val selected = currentRoute == item.route
                        val badgeCount = if (item.route == AppRoute.INCOMPLETE) incompleteCount else 0
                        Row(
                            modifier = Modifier
                                .then(if (expanded) Modifier.fillMaxWidth() else Modifier.width(56.dp))
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { onNavigate(item.route) }
                                .padding(horizontal = MouseLabSpacing.md)
                                .testTag("drawer_nav_${item.route.route}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (expanded) Arrangement.spacedBy(MouseLabSpacing.sm) else Arrangement.Center
                        ) {
                            if (!expanded && badgeCount > 0) {
                                BadgedBox(badge = { Badge { Text("$badgeCount") } }) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = if (expanded) null else item.label,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (expanded) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.titleSmall,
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
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}
