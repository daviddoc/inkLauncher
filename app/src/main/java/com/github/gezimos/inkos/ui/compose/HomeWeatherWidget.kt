package com.github.gezimos.inkos.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.weather.HourlyForecastItem
import com.github.gezimos.inkos.data.weather.SavedCity
import com.github.gezimos.inkos.data.weather.TemperatureUnit
import com.github.gezimos.inkos.data.weather.WeatherCondition
import com.github.gezimos.inkos.data.weather.WeatherFormatters
import com.github.gezimos.inkos.data.weather.WeatherSnapshot
import com.github.gezimos.inkos.style.Theme
import com.github.gezimos.inkos.ui.weather.WeatherConditionGlyph
import java.time.LocalDateTime

/**
 * Native monochrome e-ink Weather widget block for Home screen (portrait bottom slot
 * and tablet landscape right column). Displays current conditions, next 4-5 hours,
 * and a 3-day outlook directly from cached [WeatherSnapshot].
 */
@Composable
fun HomeWeatherWidgetBlock(
    city: SavedCity?,
    snapshot: WeatherSnapshot?,
    tempUnit: TemperatureUnit,
    onClick: () -> Unit,
    isFocused: Boolean = false,
    showEditMode: Boolean = false,
    fontFamily: FontFamily = FontFamily.Default,
    modifier: Modifier = Modifier
) {
    val ink = Theme.colors.text
    val bg = Theme.colors.background
    val shape = RoundedCornerShape(10.dp)
    val openCd = stringResource(R.string.home_weather_open_cd)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(shape)
            .border(
                width = if (isFocused || showEditMode) 2.dp else 1.dp,
                color = if (isFocused) ink else ink.copy(alpha = 0.42f),
                shape = shape
            )
            .background(bg, shape)
            .clickableNoRipple(onClick)
            .semantics { contentDescription = openCd }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("home_weather_widget")
    ) {
        val isWide = maxWidth >= 320.dp
        val hourCount = if (isWide) 5 else 4

        if (city == null || snapshot == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeatherConditionGlyph(
                    condition = WeatherCondition.PARTLY_CLOUDY,
                    isDay = true,
                    inkColor = ink,
                    backgroundColor = bg,
                    contentDesc = null,
                    modifier = Modifier.size(34.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = city?.name ?: stringResource(R.string.home_weather_empty_title),
                        style = TextStyle(
                            color = ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_weather_empty_subtitle),
                        style = TextStyle(
                            color = ink.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontFamily = fontFamily
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            val upcomingHours = remember(snapshot.hourly, snapshot.current.timeIso, hourCount) {
                pickUpcomingHours(snapshot.hourly, snapshot.current.timeIso, hourCount)
            }
            val threeDays = remember(snapshot.daily) {
                snapshot.daily.take(3)
            }
            val today = threeDays.firstOrNull()

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header: City + High/Low
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = city.name.uppercase(),
                        style = TextStyle(
                            color = ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            fontFamily = fontFamily
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (today != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.weather_high_low_inline,
                                WeatherFormatters.formatTemperature(today.tempMaxC, tempUnit),
                                WeatherFormatters.formatTemperature(today.tempMinC, tempUnit)
                            ),
                            style = TextStyle(
                                color = ink.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontFamily = fontFamily
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Hero: Glyph + Temperature + Condition & Feels Like
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WeatherConditionGlyph(
                        condition = snapshot.current.condition,
                        isDay = snapshot.current.isDay,
                        inkColor = ink,
                        backgroundColor = bg,
                        contentDesc = stringResource(snapshot.current.condition.descriptionResId()),
                        modifier = Modifier.size(if (isWide) 44.dp else 38.dp)
                    )
                    Text(
                        text = WeatherFormatters.formatTemperature(snapshot.current.temperatureC, tempUnit),
                        style = TextStyle(
                            color = ink,
                            fontSize = if (isWide) 32.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily
                        ),
                        maxLines = 1
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(snapshot.current.condition.descriptionResId()),
                            style = TextStyle(
                                color = ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.weather_feels_like_inline,
                                WeatherFormatters.formatTemperature(snapshot.current.apparentTemperatureC, tempUnit)
                            ),
                            style = TextStyle(
                                color = ink.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                fontFamily = fontFamily
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Next 4-5 Hours strip
                if (upcomingHours.isNotEmpty()) {
                    HorizontalDivider(thickness = 1.dp, color = ink.copy(alpha = 0.2f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        upcomingHours.forEachIndexed { idx, item ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (idx == 0) stringResource(R.string.weather_now) else item.hourLabel(),
                                    style = TextStyle(
                                        color = ink.copy(alpha = 0.75f),
                                        fontSize = 10.sp,
                                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                        fontFamily = fontFamily
                                    ),
                                    maxLines = 1
                                )
                                WeatherConditionGlyph(
                                    condition = item.condition,
                                    isDay = item.isDay,
                                    inkColor = ink,
                                    backgroundColor = bg,
                                    contentDesc = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = WeatherFormatters.formatTemperature(item.temperatureC, tempUnit),
                                    style = TextStyle(
                                        color = ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = fontFamily
                                    ),
                                    maxLines = 1
                                )
                                if (item.precipitationProbability >= 15) {
                                    Text(
                                        text = "${item.precipitationProbability}%",
                                        style = TextStyle(
                                            color = ink.copy(alpha = 0.65f),
                                            fontSize = 9.sp,
                                            fontFamily = fontFamily
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // 3-Day Outlook
                if (threeDays.isNotEmpty()) {
                    HorizontalDivider(thickness = 1.dp, color = ink.copy(alpha = 0.2f))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        threeDays.forEachIndexed { idx, day ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (idx == 0) stringResource(R.string.weather_today)
                                    else WeatherFormatters.formatDayLabel(day.dateIso),
                                    style = TextStyle(
                                        color = ink,
                                        fontSize = 12.sp,
                                        fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                        fontFamily = fontFamily
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (day.precipitationProbabilityMax >= 15) {
                                    Text(
                                        text = "${day.precipitationProbabilityMax}%",
                                        style = TextStyle(
                                            color = ink.copy(alpha = 0.68f),
                                            fontSize = 11.sp,
                                            fontFamily = fontFamily
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                }
                                WeatherConditionGlyph(
                                    condition = day.condition,
                                    isDay = true,
                                    inkColor = ink,
                                    backgroundColor = bg,
                                    contentDesc = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${WeatherFormatters.formatTemperature(day.tempMinC, tempUnit)} / ${WeatherFormatters.formatTemperature(day.tempMaxC, tempUnit)}",
                                    style = TextStyle(
                                        color = ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = fontFamily,
                                        textAlign = TextAlign.End
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.width(66.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact monochrome weather summary (glyph + temperature) rendered inline beside the date on Home.
 * Independently clickable so tapping opens Weather while tapping the date keeps its own action.
 */
@Composable
fun DateWeatherMiniInline(
    snapshot: WeatherSnapshot,
    tempUnit: TemperatureUnit,
    textColor: Color,
    backgroundColor: Color,
    fontSizeSp: Float,
    fontFamily: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tempLabel = WeatherFormatters.formatTemperature(snapshot.current.temperatureC, tempUnit)
    val cd = stringResource(R.string.weather_date_mini_cd, tempLabel)
    val iconDp = (fontSizeSp * 1.15f).coerceIn(14f, 26f).dp

    Row(
        modifier = modifier
            .clickableNoRipple(onClick)
            .semantics { contentDescription = cd }
            .testTag("home_date_weather_mini"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WeatherConditionGlyph(
            condition = snapshot.current.condition,
            isDay = snapshot.current.isDay,
            inkColor = textColor,
            backgroundColor = backgroundColor,
            contentDesc = null,
            modifier = Modifier.size(iconDp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = tempLabel,
            style = TextStyle(
                color = textColor,
                fontSize = fontSizeSp.sp,
                fontFamily = fontFamily,
                lineHeight = fontSizeSp.sp
            ),
            maxLines = 1
        )
    }
}

internal fun pickUpcomingHours(
    hourly: List<HourlyForecastItem>,
    currentTimeIso: String,
    count: Int
): List<HourlyForecastItem> {
    if (hourly.isEmpty() || count <= 0) return emptyList()
    val currentParsed = runCatching { LocalDateTime.parse(currentTimeIso.take(16)) }.getOrNull()
    val startIdx = if (currentParsed != null) {
        hourly.indexOfFirst { item ->
            val itemTime = runCatching { LocalDateTime.parse(item.timeIso.take(16)) }.getOrNull()
            itemTime != null && !itemTime.isBefore(currentParsed.withMinute(0))
        }.let { if (it < 0) 0 else it }
    } else {
        0
    }
    return hourly.drop(startIdx).take(count)
}
