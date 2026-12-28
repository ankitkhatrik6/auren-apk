package com.auren.music.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auren.music.R
import com.auren.music.ui.theme.AurenBackground
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class OnboardingPageData(
    @DrawableRes val imageRes: Int,
    val eyebrow: String,
    val title: String,
    val body: String,
    val ambientTint: Color,
)

private val onboardingPages = listOf(
    OnboardingPageData(
        imageRes = R.drawable.img_onboarding_journey_1798442490928,
        eyebrow = "01  •  AUREN JOURNEY",
        title = "Every road\nhas a soundtrack.",
        body = "Plot real routes, pair them with curated trip mixes, and save maps plus music offline so the drive never loses its vibe.",
        ambientTint = Color(0xFFD65A6E),
    ),
    OnboardingPageData(
        imageRes = R.drawable.img_onboarding_sound_1797761187063,
        eyebrow = "02  •  MUSIC & SYNCED LYRICS",
        title = "Sound, framed\nin pure glass.",
        body = "Clear Liquid Glass controls, adaptive artwork lighting, gapless playback, and real-time synced lyrics that stay out of your way.",
        ambientTint = Color(0xFFB9BDC4),
    ),
    OnboardingPageData(
        imageRes = R.drawable.img_onboarding_atmosphere_1797761188128,
        eyebrow = "03  •  OFFLINE & MEMORIES",
        title = "Take the songs\nand the route.",
        body = "Download songs, albums, and playlists with covers and lyrics for offline play. Scan local device audio anytime from Library.",
        ambientTint = Color(0xFFC8A98B),
    ),
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val isPreview = LocalInspectionMode.current

    val activeTint by animateColorAsState(
        targetValue = onboardingPages[pagerState.currentPage].ambientTint,
        animationSpec = tween(if (reducedMotion) 120 else 500),
        label = "onboarding_tint",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AurenBackground)
            .testTag("onboarding_screen"),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val page = onboardingPages[pageIdx]
            val pageOffset = (pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction
            val previewPainter = if (isPreview) painterResource(id = page.imageRes) else null

            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = page.imageRes,
                    contentDescription = page.title.replace("\n", " "),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!reducedMotion) {
                                val clamped = abs(pageOffset).coerceIn(0f, 1f)
                                scaleX = 1.04f + clamped * 0.04f
                                scaleY = 1.04f + clamped * 0.04f
                                translationX = pageOffset * -48f
                                alpha = 1f - (clamped * 0.35f)
                            }
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xC8080808),
                                0.22f to Color(0x20080808),
                                0.56f to Color(0x6E080808),
                                0.80f to Color(0xEA080808),
                                1.0f to Color(0xFF080808),
                            ),
                        ),
                )
            }
        }

        // Top chrome: wordmark + skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AurenWordmark(accentColor = activeTint)
            if (pagerState.currentPage < onboardingPages.lastIndex) {
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.testTag("onboarding_skip_button"),
                ) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = AurenTextSecondary,
                    )
                }
            }
        }

        // Bottom editorial copy + dots + primary CTA
        val current = onboardingPages[pagerState.currentPage]
        val isLast = pagerState.currentPage == onboardingPages.lastIndex
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp, vertical = 28.dp),
        ) {
            Text(
                text = current.eyebrow,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp),
                color = activeTint.copy(alpha = 0.92f),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = current.title,
                style = AurenEditorialType.serifHero.copy(fontSize = 40.sp, lineHeight = 44.sp),
                color = AurenTextPrimary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = current.body,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                color = AurenTextSecondary,
            )
            Spacer(Modifier.height(30.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(onboardingPages.size) { i ->
                        val selected = pagerState.currentPage == i
                        val width by animateDpAsState(
                            targetValue = if (selected) 26.dp else 7.dp,
                            animationSpec = tween(AurenMotion.NavTransitionMs),
                            label = "indicator_w",
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(if (selected) activeTint else Color.White.copy(alpha = 0.24f))
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(i) }
                                },
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isLast) {
                            onComplete()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AurenTextPrimary,
                        contentColor = Color(0xFF0A0A0B),
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag(if (isLast) "onboarding_get_started_button" else "onboarding_next_button"),
                ) {
                    Text(
                        text = if (isLast) "Begin" else "Continue",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
