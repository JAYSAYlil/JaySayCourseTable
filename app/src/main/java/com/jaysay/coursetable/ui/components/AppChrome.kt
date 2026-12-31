package com.jaysay.coursetable.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.AppSpacing
import com.jaysay.coursetable.ui.theme.Motion

val AppPanelShape = AppShapes.panel

/** Shared top chrome keeps navigation, titles and dividers consistent across screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Column {
            Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                navigationIcon()
                Text(title, Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                actions()
            }
            AppHairlineDivider()
        }
    }
}

@Composable
fun AppSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        trailing?.invoke()
    }
}

@Composable
fun AppHairlineDivider(modifier: Modifier = Modifier, startIndent: Dp = 0.dp) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
fun AppPanel(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    animateSelection: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val targetBg = if (selected) scheme.primaryContainer.copy(alpha = 0.68f) else scheme.surface
    val targetBorder = if (selected) scheme.primary.copy(alpha = 0.48f) else scheme.outlineVariant.copy(alpha = 0.55f)
    val background = if (animateSelection) {
        animateColorAsState(
            targetBg,
            animationSpec = Motion.eased(Motion.DURATION_SHORT),
            label = "panelBg"
        ).value
    } else targetBg
    val borderColor = if (animateSelection) {
        animateColorAsState(
            targetBorder,
            animationSpec = Motion.eased(Motion.DURATION_SHORT),
            label = "panelBorder"
        ).value
    } else targetBorder
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppPanelShape,
        color = background,
        border = BorderStroke(if (selected) 1.dp else 0.5.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(content = content)
    }
}
