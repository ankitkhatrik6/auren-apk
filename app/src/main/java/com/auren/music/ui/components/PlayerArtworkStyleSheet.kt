package com.auren.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary

/**
 * In-player Artwork Style switcher sheet displaying miniature visual previews of
 * Full, Vinyl, Vintage Frame, Glass, and Cassette styles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerArtworkStyleSheet(
    selected: PlayerArtworkStyle,
    accentColor: Color,
    onSelect: (PlayerArtworkStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF0E0E12),
        contentColor = AurenTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("artwork_style_sheet"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Style, null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text("Artwork style", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
                    Text(
                        "Choose how the center stage renders in Player",
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextSecondary,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            val rows = PlayerArtworkStyle.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { style ->
                            val isSelected = style == selected
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) accentColor.copy(alpha = 0.12f) else Color(0xFF15151A))
                                    .border(
                                        width = if (isSelected) 1.25.dp else 0.75.dp,
                                        color = if (isSelected) accentColor else Color.White.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                    .clickable {
                                        onSelect(style)
                                        onDismiss()
                                    }
                                    .padding(10.dp)
                                    .testTag("artwork_style_${style.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ArtworkStyleThumbnail(style = style, accentColor = accentColor)
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(accentColor),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF0A0A0B),
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (isSelected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtworkStyleThumbnail(
    style: PlayerArtworkStyle,
    accentColor: Color,
) {
    Canvas(modifier = Modifier.fillMaxSize(0.86f)) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        when (style) {
            PlayerArtworkStyle.FULL -> {
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(accentColor.copy(alpha = 0.65f), Color(0xFF22222A))),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                )
            }
            PlayerArtworkStyle.VINYL -> {
                val r = size.minDimension * 0.43f
                val discC = Offset(w * 0.44f, h * 0.55f)
                drawCircle(color = Color(0xFF0E0E12), radius = r, center = discC)
                drawCircle(color = Color.White.copy(alpha = 0.16f), radius = r * 0.85f, center = discC, style = Stroke(1.2f))
                drawCircle(color = Color.White.copy(alpha = 0.11f), radius = r * 0.68f, center = discC, style = Stroke(1.2f))
                drawCircle(color = accentColor.copy(alpha = 0.72f), radius = r * 0.44f, center = discC)
                drawCircle(color = Color(0xFF0A0A0D), radius = r * 0.11f, center = discC)

                // Miniature brushed-silver S-arm tonearm resting over outer grooves
                val pivot = Offset(w * 0.84f, h * 0.16f)
                drawCircle(color = Color(0xFF2B2B33), radius = w * 0.105f, center = pivot)
                drawCircle(color = Color(0xFFDCDCE4), radius = w * 0.068f, center = pivot, style = Stroke(1.4f))
                val armPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(pivot.x, pivot.y)
                    cubicTo(
                        pivot.x + w * 0.03f, pivot.y + h * 0.18f,
                        pivot.x - w * 0.07f, pivot.y + h * 0.30f,
                        pivot.x - w * 0.11f, pivot.y + h * 0.47f,
                    )
                }
                drawPath(
                    path = armPath,
                    color = Color(0xFFE4E4EC),
                    style = Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
                drawCircle(color = Color(0xFFE4E4EC), radius = w * 0.035f, center = pivot)
                // Mini headshell & stylus tip
                drawRoundRect(
                    color = Color(0xFFCBCBD4),
                    topLeft = Offset(pivot.x - w * 0.155f, pivot.y + h * 0.45f),
                    size = Size(w * 0.085f, h * 0.13f),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
            PlayerArtworkStyle.FRAMED -> {
                // Antique vintage picture frame + matte border
                drawRoundRect(
                    color = Color(0xFF4A3D31),
                    cornerRadius = CornerRadius(5.dp.toPx()),
                )
                drawRoundRect(
                    color = Color(0xFFE7DFCF),
                    topLeft = Offset(w * 0.08f, h * 0.08f),
                    size = Size(w * 0.84f, h * 0.84f),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                drawRect(
                    brush = Brush.linearGradient(listOf(accentColor.copy(alpha = 0.6f), Color(0xFF282623))),
                    topLeft = Offset(w * 0.17f, h * 0.17f),
                    size = Size(w * 0.66f, h * 0.66f),
                )
            }
            PlayerArtworkStyle.GLASS -> {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.12f),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(1.dp.toPx()),
                )
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(accentColor.copy(alpha = 0.68f), Color(0xFF1F1F28))),
                    topLeft = Offset(w * 0.14f, h * 0.14f),
                    size = Size(w * 0.72f, h * 0.72f),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                )
            }
            PlayerArtworkStyle.CASSETTE -> {
                drawRoundRect(
                    color = Color(0xFF1D1D24),
                    topLeft = Offset(0f, h * 0.15f),
                    size = Size(w, h * 0.70f),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.55f),
                    topLeft = Offset(w * 0.10f, h * 0.24f),
                    size = Size(w * 0.80f, h * 0.24f),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawCircle(color = Color(0xFFE5E2DC), radius = w * 0.10f, center = Offset(w * 0.30f, h * 0.63f))
                drawCircle(color = Color(0xFF0E0E12), radius = w * 0.045f, center = Offset(w * 0.30f, h * 0.63f))
                drawCircle(color = Color(0xFFE5E2DC), radius = w * 0.10f, center = Offset(w * 0.70f, h * 0.63f))
                drawCircle(color = Color(0xFF0E0E12), radius = w * 0.045f, center = Offset(w * 0.70f, h * 0.63f))
            }
        }
    }
}
