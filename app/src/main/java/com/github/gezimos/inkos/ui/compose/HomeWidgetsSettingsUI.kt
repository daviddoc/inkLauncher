package com.github.gezimos.inkos.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.Constants
import com.github.gezimos.inkos.data.HomeWidgetEntry
import com.github.gezimos.inkos.data.HomeWidgetKind
import com.github.gezimos.inkos.helper.AppWidgetHelper
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.style.Theme

@Composable
fun HomeWidgetsManagerContent(
    widgets: List<HomeWidgetEntry>,
    activeIndex: Int,
    onSelectActive: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onConfigure: (HomeWidgetEntry) -> Unit,
    onRemove: (HomeWidgetEntry) -> Unit,
    onAddShortcutSpace: () -> Unit,
    onAddAndroidWidget: () -> Unit,
    onAddSystemWidget: (HomeWidgetKind) -> Unit,
    widgetDebugBorder: Boolean = false,
    onToggleWidgetDebugBorder: (Boolean) -> Unit = {},
    widgetSwipeThreshold: Int = Constants.DEFAULT_WIDGET_SWIPE_THRESHOLD,
    onWidgetSwipeThresholdChange: (Int) -> Unit = {},
    widgetLongSwipeThreshold: Int = Constants.DEFAULT_WIDGET_LONG_SWIPE_THRESHOLD,
    onWidgetLongSwipeThresholdChange: (Int) -> Unit = {},
    widgetInfiniteScroll: Boolean = true,
    onToggleWidgetInfiniteScroll: (Boolean) -> Unit = {},
    widgetIndicatorPosition: com.github.gezimos.inkos.data.WidgetIndicatorPosition = com.github.gezimos.inkos.data.WidgetIndicatorPosition.NONE,
    onWidgetIndicatorPositionChange: (com.github.gezimos.inkos.data.WidgetIndicatorPosition) -> Unit = {}
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    val bgColor = Theme.colors.background
    val cardShape = RoundedCornerShape(12.dp)
    val appWidgetHelper = remember { AppWidgetHelper.getInstance(context) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (widgets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.home_widgets_empty),
                    color = textColor.copy(alpha = 0.65f),
                    fontSize = 14.sp
                )
            }
        } else {
            widgets.forEachIndexed { index, entry ->
                val isActive = index == activeIndex
                val title = remember(entry, index) {
                    widgetEntryDisplayTitle(context, entry, appWidgetHelper)
                }
                val subtitle = widgetEntrySubtitle(context, entry)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .border(
                            width = if (isActive) 2.dp else 1.dp,
                            color = if (isActive) textColor else textColor.copy(alpha = 0.25f),
                            shape = cardShape
                        )
                        .clickable { onSelectActive(index) }
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        .testTag("home_widget_row_${entry.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = widgetKindIcon(entry.kind),
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                color = textColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isActive) {
                                Text(
                                    text = stringResource(R.string.home_widgets_active_badge),
                                    color = bgColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(textColor)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                color = textColor.copy(alpha = 0.6f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { onMoveUp(index) },
                        enabled = index > 0,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("home_widget_up_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.home_widgets_move_up),
                            tint = textColor.copy(alpha = if (index > 0) 0.9f else 0.25f)
                        )
                    }
                    IconButton(
                        onClick = { onMoveDown(index) },
                        enabled = index < widgets.lastIndex,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("home_widget_down_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.home_widgets_move_down),
                            tint = textColor.copy(alpha = if (index < widgets.lastIndex) 0.9f else 0.25f)
                        )
                    }
                    IconButton(
                        onClick = { onConfigure(entry) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("home_widget_config_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.home_widgets_configure),
                            tint = textColor
                        )
                    }
                    IconButton(
                        onClick = { onRemove(entry) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("home_widget_delete_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.home_widgets_delete),
                            tint = textColor.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.home_widgets_add_section).uppercase(),
            style = SettingsTheme.typography.title,
            color = textColor.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        AddWidgetActionCard(
            icon = Icons.Rounded.Widgets,
            title = stringResource(R.string.home_widgets_add_android_widget),
            subtitle = stringResource(R.string.home_widgets_add_android_widget_desc),
            testTagName = "add_android_widget_button",
            onClick = onAddAndroidWidget
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.home_widgets_add_system_section).uppercase(),
            style = SettingsTheme.typography.title,
            color = textColor.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        val systemKinds = listOf(
            HomeWidgetKind.QUOTE,
            HomeWidgetKind.EVENTS,
            HomeWidgetKind.SHORTCUTS,
            HomeWidgetKind.TOTAL_USAGE,
            HomeWidgetKind.PAGE_DOTS,
            HomeWidgetKind.SHORTCUT_SPACE,
            HomeWidgetKind.WEATHER
        )
        systemKinds.chunked(2).forEach { rowKinds ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowKinds.forEach { kind ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(cardShape)
                            .border(1.dp, textColor.copy(alpha = 0.3f), cardShape)
                            .clickable {
                                if (kind == HomeWidgetKind.SHORTCUT_SPACE) {
                                    onAddShortcutSpace()
                                } else {
                                    onAddSystemWidget(kind)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("add_system_widget_${kind.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = widgetKindIcon(kind),
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = widgetKindDisplayName(context, kind),
                            color = textColor,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = textColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (rowKinds.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.home_widgets_gestures_section).uppercase(),
            style = SettingsTheme.typography.title,
            color = textColor.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("widget_swipe_threshold_card"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WidgetSliderRow(
                label = stringResource(R.string.home_widgets_swipe_threshold),
                valueText = "${widgetSwipeThreshold} dp",
                value = widgetSwipeThreshold.toFloat(),
                valueRange = Constants.MIN_WIDGET_SWIPE_THRESHOLD.toFloat()..Constants.MAX_WIDGET_SWIPE_THRESHOLD.toFloat(),
                onValueChange = { onWidgetSwipeThresholdChange(it.toInt()) }
            )
            Text(
                text = stringResource(R.string.home_widgets_swipe_threshold_desc),
                color = textColor.copy(alpha = 0.65f),
                fontSize = 12.sp
            )
        }

        val effectiveMinLongDp = (widgetSwipeThreshold + Constants.MIN_WIDGET_LONG_SWIPE_GAP)
            .coerceIn(Constants.MIN_WIDGET_LONG_SWIPE_THRESHOLD, Constants.MAX_WIDGET_LONG_SWIPE_THRESHOLD)
        val displayLongDp = widgetLongSwipeThreshold.coerceIn(effectiveMinLongDp, Constants.MAX_WIDGET_LONG_SWIPE_THRESHOLD)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("widget_long_swipe_threshold_card"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WidgetSliderRow(
                label = stringResource(R.string.home_widgets_long_swipe_threshold),
                valueText = "${displayLongDp} dp",
                value = displayLongDp.toFloat(),
                valueRange = effectiveMinLongDp.toFloat()..Constants.MAX_WIDGET_LONG_SWIPE_THRESHOLD.toFloat(),
                onValueChange = { onWidgetLongSwipeThresholdChange(it.toInt()) }
            )
            Text(
                text = stringResource(R.string.home_widgets_long_swipe_threshold_desc),
                color = textColor.copy(alpha = 0.65f),
                fontSize = 12.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("widget_indicator_position_card"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.home_widgets_indicator_title),
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.home_widgets_indicator_desc),
                    color = textColor.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            }
            val indicatorOptions = listOf(
                com.github.gezimos.inkos.data.WidgetIndicatorPosition.NONE to R.string.home_widgets_indicator_off,
                com.github.gezimos.inkos.data.WidgetIndicatorPosition.BOTTOM to R.string.home_widgets_indicator_bottom,
                com.github.gezimos.inkos.data.WidgetIndicatorPosition.LEFT to R.string.home_widgets_indicator_left,
                com.github.gezimos.inkos.data.WidgetIndicatorPosition.RIGHT to R.string.home_widgets_indicator_right
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                indicatorOptions.forEach { (position, labelRes) ->
                    val selected = widgetIndicatorPosition == position
                    val pillShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(pillShape)
                            .background(if (selected) textColor else bgColor)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) textColor else textColor.copy(alpha = 0.35f),
                                shape = pillShape
                            )
                            .clickable { onWidgetIndicatorPositionChange(position) }
                            .padding(horizontal = 4.dp, vertical = 8.dp)
                            .testTag("widget_indicator_option_${position.value}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            color = if (selected) bgColor else textColor,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clip(cardShape)
                .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                .clickable { onToggleWidgetInfiniteScroll(!widgetInfiniteScroll) }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("widget_infinite_scroll_toggle"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_widgets_infinite_scroll),
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        if (widgetInfiniteScroll) R.string.home_widgets_infinite_scroll_desc_on
                        else R.string.home_widgets_infinite_scroll_desc_off
                    ),
                    color = textColor.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = widgetInfiniteScroll,
                onCheckedChange = onToggleWidgetInfiniteScroll,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = bgColor,
                    checkedTrackColor = textColor,
                    uncheckedThumbColor = textColor,
                    uncheckedTrackColor = bgColor,
                    uncheckedBorderColor = textColor.copy(alpha = 0.5f)
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clip(cardShape)
                .border(1.dp, textColor.copy(alpha = 0.25f), cardShape)
                .clickable { onToggleWidgetDebugBorder(!widgetDebugBorder) }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("widget_debug_border_toggle"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_widgets_debug_border),
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.home_widgets_debug_border_desc),
                    color = textColor.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = widgetDebugBorder,
                onCheckedChange = onToggleWidgetDebugBorder,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = bgColor,
                    checkedTrackColor = textColor,
                    uncheckedThumbColor = textColor,
                    uncheckedTrackColor = bgColor,
                    uncheckedBorderColor = textColor.copy(alpha = 0.5f)
                )
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AddWidgetActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTagName: String,
    onClick: () -> Unit
) {
    val textColor = Theme.colors.text
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .border(1.5.dp, textColor, shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = textColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = textColor.copy(alpha = 0.65f),
                fontSize = 12.sp
            )
        }
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = title,
            tint = textColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun AndroidWidgetEntryConfigContent(
    entry: HomeWidgetEntry,
    widgetLabel: String,
    hasConfigureActivity: Boolean,
    onChangeWidget: () -> Unit,
    onOpenProviderConfig: () -> Unit,
    onHeightChange: (Int) -> Unit,
    onMarginStartChange: (Int) -> Unit,
    onMarginEndChange: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val textColor = Theme.colors.text
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AddWidgetActionCard(
            icon = Icons.Rounded.Widgets,
            title = stringResource(R.string.android_widget_change),
            subtitle = widgetLabel.ifBlank { stringResource(R.string.home_widget_none_summary) },
            testTagName = "android_widget_change_button",
            onClick = onChangeWidget
        )

        if (hasConfigureActivity) {
            AddWidgetActionCard(
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.android_widget_configure_provider),
                subtitle = widgetLabel,
                testTagName = "android_widget_provider_config_button",
                onClick = onOpenProviderConfig
            )
        }

        WidgetSliderRow(
            label = stringResource(R.string.android_widget_height),
            valueText = "${entry.androidWidgetHeight} dp",
            value = entry.androidWidgetHeight.toFloat(),
            valueRange = Constants.MIN_ANDROID_WIDGET_HEIGHT.toFloat()..Constants.MAX_ANDROID_WIDGET_HEIGHT.toFloat(),
            onValueChange = { onHeightChange(it.toInt()) }
        )

        WidgetSliderRow(
            label = stringResource(R.string.android_widget_margin_start),
            valueText = "${entry.androidWidgetMarginStart}%",
            value = entry.androidWidgetMarginStart.toFloat(),
            valueRange = 0f..Constants.MAX_ANDROID_WIDGET_MARGIN.toFloat(),
            onValueChange = { onMarginStartChange(it.toInt()) }
        )

        WidgetSliderRow(
            label = stringResource(R.string.android_widget_margin_end),
            valueText = "${entry.androidWidgetMarginEnd}%",
            value = entry.androidWidgetMarginEnd.toFloat(),
            valueRange = 0f..Constants.MAX_ANDROID_WIDGET_MARGIN.toFloat(),
            onValueChange = { onMarginEndChange(it.toInt()) }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .border(1.dp, textColor.copy(alpha = 0.5f), shape)
                .clickable { onRemove() }
                .padding(vertical = 12.dp)
                .testTag("android_widget_remove_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.home_widgets_delete),
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun WidgetSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val textColor = Theme.colors.text
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = valueText, color = textColor.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = textColor,
                activeTrackColor = textColor,
                inactiveTrackColor = textColor.copy(alpha = 0.25f)
            )
        )
    }
}

fun widgetKindIcon(kind: HomeWidgetKind): ImageVector = when (kind) {
    HomeWidgetKind.QUOTE -> Icons.Rounded.FormatQuote
    HomeWidgetKind.EVENTS -> Icons.Rounded.CalendarMonth
    HomeWidgetKind.SHORTCUTS -> Icons.Rounded.TouchApp
    HomeWidgetKind.TOTAL_USAGE -> Icons.Rounded.QueryStats
    HomeWidgetKind.PAGE_DOTS -> Icons.Rounded.MoreHoriz
    HomeWidgetKind.ANDROID_WIDGET -> Icons.Rounded.Widgets
    HomeWidgetKind.SHORTCUT_SPACE -> Icons.Rounded.Apps
    HomeWidgetKind.WEATHER -> Icons.Rounded.Cloud
}

fun widgetKindDisplayName(context: android.content.Context, kind: HomeWidgetKind): String = when (kind) {
    HomeWidgetKind.QUOTE -> context.getString(R.string.widget_kind_quote)
    HomeWidgetKind.EVENTS -> context.getString(R.string.widget_kind_events)
    HomeWidgetKind.SHORTCUTS -> context.getString(R.string.widget_kind_shortcuts)
    HomeWidgetKind.TOTAL_USAGE -> context.getString(R.string.widget_kind_total_usage)
    HomeWidgetKind.PAGE_DOTS -> context.getString(R.string.widget_kind_page_dots)
    HomeWidgetKind.ANDROID_WIDGET -> context.getString(R.string.widget_kind_android_widget)
    HomeWidgetKind.SHORTCUT_SPACE -> context.getString(R.string.widget_kind_shortcut_space)
    HomeWidgetKind.WEATHER -> context.getString(R.string.widget_kind_weather)
}

fun widgetEntryDisplayTitle(
    context: android.content.Context,
    entry: HomeWidgetEntry,
    appWidgetHelper: AppWidgetHelper
): String = when (entry.kind) {
    HomeWidgetKind.SHORTCUT_SPACE -> entry.shortcutSpace?.title?.ifBlank { null }
        ?: context.getString(R.string.widget_kind_shortcut_space)
    HomeWidgetKind.ANDROID_WIDGET -> {
        entry.androidWidgetLabel.ifBlank {
            appWidgetHelper.getWidgetLabel(entry.androidWidgetId).orEmpty()
        }.ifBlank { context.getString(R.string.widget_kind_android_widget) }
    }
    else -> widgetKindDisplayName(context, entry.kind)
}

fun widgetEntrySubtitle(context: android.content.Context, entry: HomeWidgetEntry): String = when (entry.kind) {
    HomeWidgetKind.SHORTCUT_SPACE -> {
        val cfg = entry.shortcutSpace
        val count = cfg?.items?.size ?: 0
        val cols = cfg?.columns ?: 3
        "${context.getString(R.string.widget_kind_shortcut_space)} · $count · ${cols} col"
    }
    HomeWidgetKind.ANDROID_WIDGET -> "${context.getString(R.string.widget_kind_android_widget)} · ${entry.androidWidgetHeight}dp"
    else -> ""
}
