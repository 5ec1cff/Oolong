package oolong.client.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import oolong.client.ui.components.inlineContentSafe
import oolong.client.ui.components.rememberTextSize
import oolong.client.util.Util.getIconColorByLevel
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun LevelBadge(level: Int, name: String, modifier: Modifier = Modifier) {
    Text(
        text = buildAnnotatedString {
            appendInlineContent("Level", alternateText = if (name.isBlank()) "$level" else "$level $name")
        },
        inlineContent = mapOf("Level" to levelBadgeInlineContent(level, name)),
        modifier = modifier.inlineContentSafe(),
    )
}

/** A level in a pentagon, joined to its title in a lighter bar. Scales with the surrounding text. */
@Composable
internal fun levelBadgeInlineContent(level: Int, name: String, onClick: (() -> Unit)? = null): InlineTextContent {
    val style = LocalTextStyle.current
    val numberStyle = style.copy(
        fontSize = style.fontSize * 0.64f,
        lineHeight = style.fontSize * 0.64f,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
    val titleStyle = numberStyle.copy(fontSize = style.fontSize * 0.74f, lineHeight = style.fontSize * 0.74f)
    val hasName = name.isNotBlank()
    val titleSize = rememberTextSize(if (hasName) name else "", titleStyle)
    val color = Color(getIconColorByLevel("$level"))
    val density = LocalDensity.current
    val heightPx = with(density) { (style.fontSize * 1.2f).toPx() }
    // A regular pentagon with a horizontal top edge and a point at the bottom
    val radiusPx = heightPx / (1 + cos(PI / 5)).toFloat()
    val diamondWidthPx = 2 * radiusPx * cos(PI / 10).toFloat()
    val centerY = radiusPx * cos(PI / 5).toFloat()
    val startPaddingPx = ceil(heightPx * 0.08f)
    val endPaddingPx = ceil(heightPx * 0.2f)
    val widthPx = ceil(diamondWidthPx) + if (hasName) titleSize.width + startPaddingPx + endPaddingPx else 0f
    val placeholder = with(density) {
        Placeholder(widthPx.toSp(), heightPx.toSp(), PlaceholderVerticalAlign.TextCenter)
    }
    return InlineTextContent(placeholder) {
        Box(
            Modifier.fillMaxSize()
                .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
                .drawWithCache {
                    val diamond = Path().apply {
                        repeat(5) { index ->
                            val angle = (-126 + index * 72) * PI / 180
                            val x = diamondWidthPx / 2 + radiusPx * cos(angle).toFloat()
                            val y = centerY + radiusPx * sin(angle).toFloat()
                            if (index == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    val barHeight = heightPx * 0.74f
                    onDrawBehind {
                        if (hasName) {
                            drawRoundRect(
                                color.copy(alpha = 0.25f),
                                topLeft = Offset(diamondWidthPx / 2, centerY - barHeight / 2),
                                size = Size(size.width - diamondWidthPx / 2, barHeight),
                                cornerRadius = CornerRadius(barHeight * 0.18f),
                            )
                        }
                        drawPath(diamond, color)
                    }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(with(density) { (centerY * 2).toDp() }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.width(with(density) { diamondWidthPx.toDp() }).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$level", style = numberStyle, color = Color.White, maxLines = 1)
                }
                if (hasName) {
                    Text(
                        name,
                        style = titleStyle,
                        color = color,
                        maxLines = 1,
                        modifier = Modifier.padding(
                            start = with(density) { startPaddingPx.toDp() },
                            end = with(density) { endPaddingPx.toDp() },
                        ),
                    )
                }
            }
        }
    }
}
