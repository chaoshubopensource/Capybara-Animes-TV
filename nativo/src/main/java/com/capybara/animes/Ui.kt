package com.capybara.animes

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

val BG = Color(0xFF111111)
val S1 = Color(0xFF191919)
val S2 = Color(0xFF1F1F1F)
val S3 = Color(0xFF2A2A2A)
val GRAY = Color(0xFFA5A5A5)

val COLORS = listOf(0xFFFF7A1A, 0xFF8B5CF6, 0xFF3B82F6, 0xFF16A34A, 0xFFEC4899, 0xFFED4B48).map { Color(it) }
val accent: Color
    get() {
        Store.version
        return COLORS.getOrElse(Store.color) { COLORS[5] }
    }

/** ícone de traço, com o mesmo desenho (SVG) do site */
private fun icon(d: String, fill: Boolean = false): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            PathParser().parsePathString(d).toNodes(),
            fill = if (fill) SolidColor(Color.White) else null,
            stroke = if (fill) null else SolidColor(Color.White),
            strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
        ).build()

val IHome = icon("M3 10 L12 3 L21 10 V20 A1 1 0 0 1 20 21 H15 V15 H9 V21 H4 A1 1 0 0 1 3 20 Z")
val ISearch = icon("M11 4 A7 7 0 1 0 11 18 A7 7 0 1 0 11 4 Z M21 21 L16.7 16.7")
val IList = icon("M6 3 H18 A1 1 0 0 1 19 4 V21 L12 17 L5 21 V4 A1 1 0 0 1 6 3 Z")
val IUser = icon("M12 4 A4 4 0 1 0 12 12 A4 4 0 1 0 12 4 Z M4 21 A8 8 0 0 1 20 21")
val IPlay = icon("M7 4 L20 12 L7 20 Z", true)
val IPause = icon("M6 5 H10 V19 H6 Z M14 5 H18 V19 H14 Z", true)
val IBack = icon("M19 12 H5 M11 6 L5 12 L11 18")
val IClose = icon("M6 6 L18 18 M18 6 L6 18")
val ICheck = icon("M5 12 L10 17 L19 7")
val IInfo = icon("M12 11 V17 M12 7 V7.4")
val IGear = icon("M12 9 A3 3 0 1 0 12 15 A3 3 0 1 0 12 9 Z M12 2 V5 M12 19 V22 M2 12 H5 M19 12 H22 M5 5 L7 7 M17 17 L19 19 M19 5 L17 7 M7 17 L5 19")
val IAspect = icon("M3 5 H21 V19 H3 Z M7 12 V9 H10 M17 12 V15 H14")
val IPip = icon("M3 5 H21 V19 H3 Z M13 13 H18 V16 H13 Z")
val IRight = icon("M9 6 L15 12 L9 18")
val ICast = icon("M3 8 V5 H21 V19 H14 M3 12 A7 7 0 0 1 10 19 M3 16 A3 3 0 0 1 6 19")
val IBell = icon("M6 16 V11 A6 6 0 0 1 18 11 V16 L20 18 H4 Z M10 21 H14")
private const val BELL_ON = "M6 16 V11 A6 6 0 0 1 18 11 V16 L20 18 H4 Z"
val IBellFull = icon(BELL_ON, true)
val IPlus = icon("M12 5 V19 M5 12 H19")
private const val HEART = "M12 20 C5 15 3 12 3 8.5 C3 6 5 4 7.5 4 C9.5 4 11 5 12 6.5 C13 5 14.500 4 16.500 4 C19 4 21 6 21 8.5 C21 12 19 15 12 20 Z"
val IHeart = icon(HEART)
val IHeartFull = icon(HEART, true)
private const val THUMB = "M7 10 L11 3 C13 3 14 4 13.500 6 L13 9 H19 C20 9 21 10 20.700 11.500 L19 19 C18.800 20 18 21 17 21 H7 Z M3 10 H7 V21 H3 Z"
val IThumb = icon(THUMB)
val IThumbFull = icon(THUMB, true)
val IChat = icon("M4 5 H20 V17 H10 L5 21 V17 H4 Z")
val IShare = icon("M18 3 A2.500 2.500 0 1 0 18 8 A2.500 2.500 0 1 0 18 3 Z M6 9.500 A2.500 2.500 0 1 0 6 14.500 A2.500 2.500 0 1 0 6 9.500 Z M18 16 A2.500 2.500 0 1 0 18 21 A2.500 2.500 0 1 0 18 16 Z M8.200 10.800 L15.800 6.700 M8.200 13.200 L15.800 17.300")
val IDown = icon("M6 9 L12 15 L18 9")
val ISort = icon("M7 4 V20 M3 8 L7 4 L11 8 M14 11 H17 M14 15 H19 M14 19 H21")
val IMenu = icon("M4 7 H20 M4 12 H20 M4 17 H20")
val IEdit = icon("M4 20 H8 L19 9 L15 5 L4 16 Z")
val ISwap = icon("M15 4 H19 V20 H15 M10 8 L14 12 L10 16 M14 12 H4")
val IEyeOff = icon("M3 3 L21 21 M10 6 C16 5 20 10 21 12 L18.500 15 M6 7.500 C4 9 3 12 3 12 C5 16 9 19 14 18")

fun img(u: String, w: String) = u.replace("/w1280/", "/$w/").replace("/w500/", "/$w/").replace("/original/", "/$w/")

@Composable
fun Picture(url: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop) =
    AsyncImage(model = url.ifEmpty { null }, contentDescription = null, contentScale = scale, modifier = modifier)

@Composable
fun Title(text: String) = Text(
    text, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.padding(start = 16.dp, top = 26.dp, bottom = 12.dp, end = 16.dp)
)

@Composable
fun Poster(a: Anime, modifier: Modifier, open: (Anime) -> Unit) {
    Box(modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(S2).clickable { open(a) }, Alignment.Center) {
        if (a.poster.isEmpty()) Text(a.name, color = GRAY, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
        else Picture(img(a.poster, "w342"), Modifier.fillMaxSize())
    }
}

@Composable
fun PosterRow(title: String, list: List<Anime>, open: (Anime) -> Unit) {
    val w = (LocalConfiguration.current.screenWidthDp * 0.27f).dp
    Column {
        Title(title)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list) { Poster(it, Modifier.width(w), open) }
        }
    }
}

/** grade de 3 colunas em linhas, pra poder ficar dentro de uma lista que rola */
@Composable
fun GridLine(line: List<Anime>, open: (Anime) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            Box(Modifier.weight(1f)) { line.getOrNull(i)?.let { Poster(it, Modifier.fillMaxWidth(), open) } }
        }
    }
}

@Composable
fun BigButton(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(color).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Int = 38, bg: Color = Color(0x8C000000), onClick: () -> Unit) {
    Box(modifier.size(size.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.52f).dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.press(onClick: () -> Unit, onLong: () -> Unit) = this.combinedClickable(onClick = onClick, onLongClick = onLong)

val FONT = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal), Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold), Font(R.font.figtree_extrabold, FontWeight.ExtraBold)
)
