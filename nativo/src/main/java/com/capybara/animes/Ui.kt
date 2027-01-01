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
val IPlay = icon("M8 6.82 V17.18 C8 17.97 8.87 18.45 9.54 18.02 L17.68 12.84 C18.3 12.45 18.3 11.55 17.68 11.15 L9.54 5.98 C8.87 5.55 8 6.03 8 6.82 Z", true)
val IPause = icon("M8 19 C9.1 19 10 18.1 10 17 V7 C10 5.9 9.1 5 8 5 C6.9 5 6 5.9 6 7 V17 C6 18.1 6.9 19 8 19 Z M14 7 V17 C14 18.1 14.9 19 16 19 C17.1 19 18 18.1 18 17 V7 C18 5.9 17.1 5 16 5 C14.9 5 14 5.9 14 7 Z", true)
val IFit = icon("M17 4 H20 C21.1 4 22 4.9 22 6 V8 H20 V6 H17 Z M4 8 V6 H7 V4 H4 C2.9 4 2 4.9 2 6 V8 Z M20 16 V18 H17 V20 H20 C21.1 20 22 19.1 22 18 V16 Z M7 18 H4 V16 H2 V18 C2 19.1 2.9 20 4 20 H7 Z M18 8 H6 V16 H18 Z M16 14 H8 V10 H16 Z", true)
val IVolume = icon("M3 9 V15 H7 L12 20 V4 L7 9 Z M16.5 12 C16.5 10.23 15.48 8.71 14 7.97 V16.02 C15.48 15.29 16.5 13.77 16.5 12 Z M14 3.23 V5.29 C16.89 6.15 19 8.83 19 12 C19 15.17 16.89 17.85 14 18.71 V20.77 C18.01 19.86 21 16.28 21 12 C21 7.72 18.01 4.14 14 3.23 Z", true)
val IBack = icon("M20 11 H7.83 L13.42 5.41 L12 4 L4 12 L12 20 L13.41 18.59 L7.83 13 H20 Z", true)
val IClose = icon("M6 6 L18 18 M18 6 L6 18")
val ICheck = icon("M5 12 L10 17 L19 7")
val IInfo = icon("M12 11 V17 M12 7 V7.4")
val IGear = icon("M19.14 12.94 C19.18 12.64 19.2 12.33 19.2 12 C19.2 11.68 19.18 11.36 19.13 11.06 L21.16 9.48 C21.34 9.34 21.39 9.07 21.28 8.87 L19.36 5.55 C19.24 5.33 18.99 5.26 18.77 5.33 L16.38 6.29 C15.88 5.91 15.35 5.59 14.76 5.35 L14.4 2.81 C14.36 2.57 14.16 2.4 13.92 2.4 L10.08 2.4 C9.84 2.4 9.65 2.57 9.61 2.81 L9.25 5.35 C8.66 5.59 8.12 5.92 7.63 6.29 L5.24 5.33 C5.02 5.25 4.77 5.33 4.65 5.55 L2.74 8.87 C2.62 9.08 2.66 9.34 2.86 9.48 L4.89 11.06 C4.84 11.36 4.8 11.69 4.8 12 C4.8 12.31 4.82 12.64 4.87 12.94 L2.84 14.52 C2.66 14.66 2.61 14.93 2.72 15.13 L4.64 18.45 C4.76 18.67 5.01 18.74 5.23 18.67 L7.62 17.71 C8.12 18.09 8.65 18.41 9.24 18.65 L9.6 21.19 C9.65 21.43 9.84 21.6 10.08 21.6 L13.92 21.6 C14.16 21.6 14.36 21.43 14.39 21.19 L14.75 18.65 C15.34 18.41 15.88 18.09 16.37 17.71 L18.76 18.67 C18.98 18.75 19.23 18.67 19.35 18.45 L21.27 15.13 C21.39 14.91 21.34 14.66 21.15 14.52 Z M12 15.6 C10.02 15.6 8.4 13.98 8.4 12 C8.4 10.02 10.02 8.4 12 8.4 C13.98 8.4 15.6 10.02 15.6 12 C15.6 13.98 13.98 15.6 12 15.6 Z", true)
val IAspect = icon("M19 12 H17 V15 H14 V17 H19 Z M7 9 H10 V7 H5 V12 H7 Z M21 3 H3 C1.9 3 1 3.9 1 5 V19 C1 20.1 1.9 21 3 21 H21 C22.1 21 23 20.1 23 19 V5 C23 3.9 22.1 3 21 3 Z M21 19.01 H3 V4.99 H21 Z", true)
val IPip = icon("M19 11 H11 V17 H19 Z M23 19 V4.98 C23 3.88 22.1 3 21 3 H3 C1.9 3 1 3.88 1 4.98 V19 C1 20.1 1.9 21 3 21 H21 C22.1 21 23 20.1 23 19 Z M21 19.02 H3 V4.97 H21 Z", true)
val IRight = icon("M9 6 L15 12 L9 18")
val ICast = icon("M21 3 H3 C1.9 3 1 3.9 1 5 V8 H3 V5 H21 V19 H14 V21 H21 C22.1 21 23 20.1 23 19 V5 C23 3.9 22.1 3 21 3 Z M1 18 V21 H4 C4 19.34 2.66 18 1 18 Z M1 14 V16 C3.76 16 6 18.24 6 21 H8 C8 17.13 4.87 14 1 14 Z M1 10 V12 C5.97 12 10 16.03 10 21 H12 C12 14.92 7.07 10 1 10 Z", true)
val IBell = icon("M6 16 V11 A6 6 0 0 1 18 11 V16 L20 18 H4 Z M10 21 H14")
private const val BELL_ON = "M6 16 V11 A6 6 0 0 1 18 11 V16 L20 18 H4 Z"
val IBellFull = icon(BELL_ON, true)
val IPlus = icon("M12 5 V19 M5 12 H19")
private const val HEART = "M12 20 C5 15 3 12 3 8.5 C3 6 5 4 7.5 4 C9.5 4 11 5 12 6.5 C13 5 14.500 4 16.500 4 C19 4 21 6 21 8.5 C21 12 19 15 12 20 Z"
val IHeart = icon(HEART)
val IHeartFull = icon(HEART, true)
val IHd = icon("M19 3 H5 C3.89 3 3 3.9 3 5 V19 C3 20.1 3.89 21 5 21 H19 C20.1 21 21 20.1 21 19 V5 C21 3.9 20.1 3 19 3 Z M11 15 H9.5 V13 H7.5 V15 H6 V9 H7.5 V11.500 H9.500 V9 H11 Z M13 9 H17 C17.55 9 18 9.45 18 10 V14 C18 14.55 17.55 15 17 15 H13 Z M14.500 13.500 H16.500 V10.500 H14.500 Z", true)
val ISpeed = icon("M12 3 A9 9 0 1 0 12 21 A9 9 0 1 0 12 3 Z M10 8.5 L16 12 L10 15.5 Z")
val IAudio = icon("M12 3 V13.55 C11.41 13.21 10.73 13 10 13 C7.79 13 6 14.79 6 17 S7.79 21 10 21 S14 19.21 14 17 V7 H18 V3 Z", true)
val ICc = icon("M3 5 H21 V19 H3 Z M10 10 H8 A1 1 0 0 0 7 11 V13 A1 1 0 0 0 8 14 H10 M17 10 H15 A1 1 0 0 0 14 11 V13 A1 1 0 0 0 15 14 H17")
val ICalendar = icon("M19 4 H18 V2 H16 V4 H8 V2 H6 V4 H5 C3.9 4 3 4.9 3 6 V20 C3 21.1 3.9 22 5 22 H19 C20.1 22 21 21.1 21 20 V6 C21 4.9 20.1 4 19 4 Z M19 20 H5 V9 H19 Z M7 11 H12 V16 H7 Z", true)
private const val THUMB = "M7 10 L11 3 C13 3 14 4 13.500 6 L13 9 H19 C20 9 21 10 20.700 11.500 L19 19 C18.800 20 18 21 17 21 H7 Z M3 10 H7 V21 H3 Z"
val IThumb = icon(THUMB)
val IThumbFull = icon(THUMB, true)
val IChat = icon("M21 6 H19 V15 H6 V17 C6 17.55 6.45 18 7 18 H18 L22 22 V7 C22 6.45 21.55 6 21 6 Z M17 12 V3 C17 2.45 16.55 2 16 2 H3 C2.45 2 2 2.45 2 3 V17 L6 13 H16 C16.55 13 17 12.55 17 12 Z", true)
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
    text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.padding(start = 19.dp, top = 20.dp, bottom = 10.dp, end = 19.dp)
)

@Composable
fun Poster(a: Anime, modifier: Modifier, open: (Anime) -> Unit) {
    Box(modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(7.dp)).background(S2).clickable { open(a) }, Alignment.Center) {
        if (a.poster.isEmpty()) Text(a.name, color = GRAY, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
        else Picture(img(a.poster, "w342"), Modifier.fillMaxSize())
    }
}

@Composable
fun PosterRow(title: String, list: List<Anime>, open: (Anime) -> Unit) {
    val w = (LocalConfiguration.current.screenWidthDp * 0.255f).dp
    Column {
        Title(title)
        LazyRow(contentPadding = PaddingValues(horizontal = 19.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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
