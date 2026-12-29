package com.example.weatherforecast.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.weatherforecast.model.WeatherSnapshot
import com.example.weatherforecast.util.WeatherIcons

/**
 * 天气的展示组件：温度与天气文字的拼接只发生在这里，模型里不存拼好的文案。
 */
@Composable
fun WeatherBadge(
    weather: WeatherSnapshot,
    modifier: Modifier = Modifier,
    iconSize: Dp = 16.dp
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = WeatherIcons.iconRes(weather.weatherIcon)),
            contentDescription = weather.weatherText,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(iconSize)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = listOf(weather.temperature, weather.weatherText)
                .filter { !it.isNullOrBlank() }
                .joinToString(" "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
