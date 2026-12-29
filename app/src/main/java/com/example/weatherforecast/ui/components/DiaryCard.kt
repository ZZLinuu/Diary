package com.example.weatherforecast.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.ui.theme.DeepBlue
import com.example.weatherforecast.ui.theme.Paper
import com.example.weatherforecast.util.DateFormatter

/**
 * 列表卡片：左列"日期 + 天气"竖排，右侧正文摘要，整体垂直居中。
 * 只读 Entity，不做任何字段加工（展示拼接交给 WeatherBadge）。
 */
@Composable
fun DiaryCard(
    diary: DiaryEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
   Row(
       modifier = Modifier
           .fillMaxWidth()
           .height(132.dp),
       verticalAlignment = Alignment.CenterVertically,
   ){
       Column(
           //设置min防止气温过长 可自动扩充
           modifier = Modifier
               .widthIn(min = 96.dp)
               .padding(8.dp),
           horizontalAlignment = Alignment.CenterHorizontally
       ){
           Text(
               text = DateFormatter.formatShort(diary.diaryDate),
               style = MaterialTheme.typography.titleLarge,
               fontWeight = FontWeight.SemiBold,
               fontStyle = FontStyle.Italic,
               color = DeepBlue
           )
           Text(
               text = DateFormatter.yearOf(diary.diaryDate).toString(),
               style = MaterialTheme.typography.labelSmall,
               color = MaterialTheme.colorScheme.onSurfaceVariant
           )
           diary.weather?.let { weather ->
               WeatherBadge(
                   weather = weather,
                   iconSize = 14.dp,
                   modifier = Modifier.padding(top = 6.dp)
               )
           }
       }
       Spacer(modifier = Modifier.width(20.dp))
       Card(onClick = onClick,
           modifier = modifier.weight(1f).fillMaxHeight(),
           colors = CardDefaults.cardColors(containerColor = Paper),
           elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)

       ){
           Column(
               modifier = Modifier
                   .fillMaxSize()
                   .padding(10.dp),
               verticalArrangement = Arrangement.Center,
               horizontalAlignment = Alignment.Start,
           ){
               Text(
                   text = diary.content.trim().ifBlank { "（无正文）" },
                   style = MaterialTheme.typography.bodyLarge,
                   maxLines = 3,
                   overflow = TextOverflow.Ellipsis,
               )
           }
       }
   }
}
