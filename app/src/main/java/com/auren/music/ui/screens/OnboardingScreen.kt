package com.auren.music.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.R
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.theme.AurenBackground
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.AurenTextMuted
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
        imageRes = R.drawable.img_onboarding_sound_1797761187063,
        eyebrow = "01  •  PRECISION AUDIO",
        title = "Sound,\nreimagined.",
        body = "Calm editorial design, gapless background playback, and translucent controls that step aside so the music leads.",
        ambientTint = Color(0xFFB9BDC4),
    ),
    OnboardingPageData(
        imageRes = R.drawable.img_onboarding_world_1797761187855,
        eyebrow = "02  •  ADAPTIVE ATMOSPHERE",
        title = "Every album\nhas a world.",
        body = "AUREN harmonizes ambient lighting, playback accents, and glass tints directly from the artwork playing right now.",
        ambientTint = Color(0xFF9C8CB8),
    ),
    OnboardingPageData(
        imageRes = R.drawable.img_onboarding_atmosphere_1797761188128,
        eyebrow = "03  •  PERSONAL ARCHIVE",
        title = "Your music.\nYour atmosphere.",
        body = "Curate playlists, explore your chronological listening timeline, sync lyrics, and play local audio effortlessly.",
        ambientTint = Color(0xFFC8A98B),
    ),
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    onRequestLocalPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    var showPermissionPrimer by remember { mutableStateOf(false) }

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

            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = page.imageRes),
                    contentDescription = page.title.replace("\n", " "),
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
                // Editorial scrim so serif display typography always reads crisply on OLED black
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xCC080808),
                                0.22f to Color(0x28080808),
                                0.56f to Color(0x70080808),
                                0.80f to Color(0xEB080808),
                                1.0f to Color(0xFF080808),
                            )
                        )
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
            if (pagerState.currentPage < onboardingPages.lastIndex && !showPermissionPrimer) {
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

        // Bottom editorial copy + indicator + primary CTA
        if (!showPermissionPrimer) {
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
                    color = activeTint.copy(alpha = 0.90f),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = current.title,
                    style = AurenEditorialType.serifHero.copy(fontSize = 42.sp, lineHeight = 46.sp),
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
                    // Minimal expanding dot indicators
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
                                showPermissionPrimer = true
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
        } else {
            // Optional permission primer — never forces permissions at launch
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8050507))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(30.dp),
                    elevated = true,
                    tintAlpha = 0.10f,
                    baseAlpha = 0.88f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AurenApertureMark(size = 40.dp, tint = activeTint)
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = "Optional access",
                            style = AurenEditorialType.serifHeadline,
                            color = AurenTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Enable these only if you want AUREN to discover on-device tracks and keep playback controls visible.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AurenTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(22.dp))
                        PermissionReasonRow(
                            icon = Icons.Outlined.FolderOpen,
                            title = "Local audio library",
                            subtitle = "Reads audio files stored on your device. You can also pick files manually anytime.",
                        )
                        Spacer(Modifier.height(14.dp))
                        PermissionReasonRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = "Playback controls",
                            subtitle = "Shows live track info, synced lyrics, and skip controls on your lock screen.",
                        )
                        Spacer(Modifier.height(26.dp))
                        Button(
                            onClick = {
                                onRequestLocalPermissions()
                                onComplete()
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AurenTextPrimary,
                                contentColor = Color(0xFF0A0A0B),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("onboarding_allow_permissions_button"),
                        ) {
                            Text("Enable & enter AUREN", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = onComplete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("onboarding_not_now_button"),
                        ) {
                            Text("Not now", color = AurenTextMuted, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionReasonRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AurenTextPrimary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AurenTextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
        }
    }
}
