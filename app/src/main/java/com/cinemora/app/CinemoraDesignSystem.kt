package com.cinemora.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CinemoraInk = Color(0xFF090610)
private val CinemoraPanel = Color(0xFF151021)
private val CinemoraViolet = Color(0xFF9656FF)
private val CinemoraLavender = Color(0xFFC49AFF)
private val CinemoraSilver = Color(0xFFF0EAF8)
private val CinemoraMuted = Color(0xFFA99FBD)
private val CinemoraOutline = Color(0xFF38264F)

/** Five-ring / five-star CINEMORA mark used throughout the redesigned interface. */
@Composable
internal fun CinemoraBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val base = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height * 0.62f
        drawCircle(CinemoraInk, radius = base * 0.49f, center = Offset(cx, cy))
        for (index in 0 until 5) {
            drawCircle(
                color = CinemoraViolet.copy(alpha = 0.92f - index * 0.07f),
                radius = base * (0.405f - index * 0.064f),
                center = Offset(cx, cy),
                style = Stroke(width = (base * 0.022f).coerceAtLeast(1.1f))
            )
        }
        val play = Path().apply {
            moveTo(cx - base * 0.055f, cy - base * 0.105f)
            lineTo(cx + base * 0.105f, cy)
            lineTo(cx - base * 0.055f, cy + base * 0.105f)
            close()
        }
        drawPath(play, CinemoraSilver)
        val starX = listOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
        starX.forEachIndexed { index, x ->
            val radius = base * (if (index == 2) 0.050f else 0.039f)
            val center = Offset(base * x, base * 0.105f)
            val star = Path()
            for (point in 0 until 10) {
                val angle = -PI / 2.0 + point * PI / 5.0
                val distance = if (point % 2 == 0) radius else radius * 0.43f
                val px = center.x + cos(angle).toFloat() * distance
                val py = center.y + sin(angle).toFloat() * distance
                if (point == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, CinemoraSilver.copy(alpha = 0.95f))
        }
    }
}

@Composable
internal fun CinemoraBrandHeader(
    onSearch: () -> Unit,
    onTools: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CinemoraBrandMark(size = 48.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                "CINEMORA",
                color = CinemoraSilver,
                fontSize = 23.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.1.sp,
                maxLines = 1
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(20.dp).height(2.dp).clip(CircleShape).background(CinemoraViolet))
                Spacer(Modifier.width(7.dp))
                Text("عالم سينمائي بلغتك", color = CinemoraMuted, fontSize = 10.sp)
            }
        }
        Surface(
            modifier = Modifier.clip(CircleShape).clickable(onClick = onSearch),
            color = Color(0xFF20142F),
            shape = CircleShape,
            border = androidx.compose.foundation.BorderStroke(1.dp, CinemoraOutline)
        ) {
            Text("⌕", color = CinemoraLavender, fontSize = 23.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        TextButton(onClick = onTools, contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)) {
            Text("أدوات", color = CinemoraMuted, fontSize = 9.sp)
        }
    }
}

@Composable
internal fun CinemoraFeaturedHero(
    title: String,
    subtitle: String,
    imageUrl: String?,
    onWatch: () -> Unit,
    onExplore: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(27.dp))
            .border(1.dp, CinemoraOutline.copy(alpha = 0.8f), RoundedCornerShape(27.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF372052), Color(0xFF170F25), CinemoraInk)
                )
            )
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0x22090610),
                        0.36f to Color(0x55090610),
                        1.0f to Color(0xF5090610)
                    )
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(Color(0xC9090610), Color(0x22090610), Color(0x11090610))
                )
            )
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 19.dp, vertical = 17.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Color(0xB820142F),
                    shape = RoundedCornerShape(50.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x669656FF))
                ) {
                    Text(
                        "CINEMORA  •  SELECTED",
                        color = CinemoraLavender,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                CinemoraBrandMark(size = 35.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    title,
                    color = CinemoraSilver,
                    fontSize = 25.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    color = Color(0xFFE0D6F0),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Button(
                        onClick = onWatch,
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemoraLavender,
                            contentColor = CinemoraInk
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 19.dp, vertical = 7.dp
                        )
                    ) {
                        Text("شاهد الآن  ▶", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onExplore) {
                        Text("استكشف السينما  →", color = CinemoraSilver, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
