package dev.koda.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.koda.core.model.ImportService
import dev.koda.core.model.Track
import dev.koda.core.model.formatDuration

@Composable
fun ArtworkImage(
    artworkUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    placeholderIcon: ImageVector = Icons.Rounded.MusicNote
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant

    if (artworkUri.isNullOrBlank()) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = contentDescription,
                tint = iconTint
            )
        }
    } else {
        var isLoaded by remember(artworkUri) { mutableStateOf(false) }
        Box(
            modifier = modifier
                .clip(shape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            if (!isLoaded) {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = null,
                    tint = iconTint.copy(alpha = 0.6f)
                )
            }
            AsyncImage(
                model = artworkUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { isLoaded = true },
                onError = { isLoaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun AnimatedEqualizerBars(
    color: Color,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bar1: Float
    val bar2: Float
    val bar3: Float
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "eqBars")
        val a1 by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq1"
        )
        val a2 by transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(560, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq2"
        )
        val a3 by transition.animateFloat(
            initialValue = 0.40f,
            targetValue = 0.90f,
            animationSpec = infiniteRepeatable(
                animation = tween(480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq3"
        )
        bar1 = a1
        bar2 = a2
        bar3 = a3
    } else {
        bar1 = 0.32f
        bar2 = 0.55f
        bar3 = 0.38f
    }

    Box(
        modifier = modifier
            .size(18.dp)
            .drawBehind {
                val barWidth = size.width / 5f
                val gap = barWidth
                val levels = floatArrayOf(bar1, bar2, bar3)
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
                levels.forEachIndexed { idx, frac ->
                    val h = (size.height * frac).coerceAtLeast(barWidth)
                    val x = idx * (barWidth + gap)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius
                    )
                }
            }
    )
}

@Composable
fun PlaylistCoverCollage(
    explicitCoverUri: String?,
    trackCovers: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp)
) {
    val distinctTrackCovers = remember(trackCovers) {
        trackCovers.filter { it.isNotBlank() }.distinct().take(4)
    }
    val covers = remember(explicitCoverUri, distinctTrackCovers) {
        when {
            !explicitCoverUri.isNullOrBlank() && distinctTrackCovers.size <= 1 -> listOf(explicitCoverUri)
            distinctTrackCovers.isNotEmpty() -> distinctTrackCovers
            !explicitCoverUri.isNullOrBlank() -> listOf(explicitCoverUri)
            else -> emptyList()
        }
    }
    val gap = 2.dp
    val cellShape = RoundedCornerShape(0.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        when (covers.size) {
            0 -> ArtworkImage(
                artworkUri = null,
                contentDescription = contentDescription,
                shape = cellShape,
                placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                modifier = Modifier.fillMaxSize()
            )
            1 -> ArtworkImage(
                artworkUri = covers[0],
                contentDescription = contentDescription,
                shape = cellShape,
                placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                modifier = Modifier.fillMaxSize()
            )
            2 -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                ArtworkImage(
                    artworkUri = covers[0],
                    contentDescription = null,
                    shape = cellShape,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                ArtworkImage(
                    artworkUri = covers[1],
                    contentDescription = null,
                    shape = cellShape,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            3 -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                ArtworkImage(
                    artworkUri = covers[0],
                    contentDescription = null,
                    shape = cellShape,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    ArtworkImage(
                        artworkUri = covers[1],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    ArtworkImage(
                        artworkUri = covers[2],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
            else -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    ArtworkImage(
                        artworkUri = covers[0],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    ArtworkImage(
                        artworkUri = covers[1],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    ArtworkImage(
                        artworkUri = covers[2],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    ArtworkImage(
                        artworkUri = covers[3],
                        contentDescription = null,
                        shape = cellShape,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackListItem(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    moreContentDescription: String,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = isCurrent
) {
    val haptic = LocalHapticFeedback.current
    val containerColor = if (isCurrent) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    }
    val titleColor = if (isCurrent) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = if (isCurrent) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMoreClick()
                }
            )
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            ArtworkImage(
                artworkUri = track.artworkUri,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(if (isCurrent) 14.dp else 10.dp)
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(
                        color = MaterialTheme.colorScheme.onPrimary,
                        isPlaying = isPlaying
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
            color = subtitleColor
        )

        Spacer(modifier = Modifier.width(10.dp))

        ExpressiveIconButton(
            icon = Icons.Rounded.MoreVert,
            contentDescription = moreContentDescription,
            onClick = onMoreClick,
            size = 42.dp,
            contentColor = subtitleColor,
            modifier = Modifier.padding(end = 4.dp)
        )
    }
}

@Composable
fun rememberPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f
): State<Float> {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = KodaMotion.scaleSpring(),
        label = "tactilePressScale"
    )
}

@Composable
fun ExpressivePlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    playDescription: String,
    pauseDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val morphProgress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = KodaMotion.scaleSpring(),
        label = "playMorphProgress"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = KodaMotion.scaleSpring(),
        label = "playPressScale"
    )
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = (now - lastNanos) / 1_000_000_000f
            lastNanos = now
            rotationDeg = (rotationDeg + dtSec * 22f) % 360f
        }
    }
    val shape = remember(morphProgress) {
        MorphPolygonShape(KodaPolygonShapes.PlayPauseMorph, morphProgress)
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                rotationZ = rotationDeg
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) pauseDescription else playDescription,
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer { rotationZ = -rotationDeg }
            )
        }
    }
}

@Composable
fun ExpressiveToggleIconButton(
    checked: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    activeContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    inactiveContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = KodaMotion.scaleSpring(),
        label = "toggleScale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (checked || pressed) 14.dp else 24.dp,
        animationSpec = KodaMotion.spatialSpring(),
        label = "toggleCorner"
    )
    val bgColor by animateColorAsState(
        targetValue = if (checked) activeContainerColor else Color.Transparent,
        animationSpec = KodaMotion.effectsSpring(),
        label = "toggleBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (checked) activeContentColor else inactiveContentColor,
        animationSpec = KodaMotion.effectsSpring(),
        label = "toggleFg"
    )

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        contentColor = fgColor,
        interactionSource = interactionSource,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun EmptyStateBlock(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = StaticPolygonShape(KodaPolygonShapes.SquirclePolygon),
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ServiceSourceBadge(
    service: ImportService?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp
) {
    when (service) {
        ImportService.SPOTIFY -> Image(
            painter = painterResource(R.drawable.ic_logo_spotify),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(iconSize)
        )
        ImportService.YANDEX_MUSIC -> Image(
            painter = painterResource(R.drawable.ic_logo_yandex_music),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(iconSize)
        )
        ImportService.YOUTUBE -> Image(
            painter = painterResource(R.drawable.ic_logo_youtube),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(iconSize)
        )
        ImportService.YOUTUBE_MUSIC -> Image(
            painter = painterResource(R.drawable.ic_logo_youtube_music),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(iconSize)
        )
        ImportService.DYSPRIX -> Image(
            painter = painterResource(R.drawable.ic_logo_dysprix),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(iconSize)
        )
        ImportService.M3U_FILE,
        ImportService.CSV_FILE,
        ImportService.JSON_FILE -> Icon(
            imageVector = Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier.size(iconSize)
        )
        null -> Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.size(iconSize)
        )
    }
}
