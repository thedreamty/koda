package dev.koda.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Immutable
data class ExpressiveNavTab(
    val id: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun ExpressiveFloatingNavBar(
    tabs: List<ExpressiveNavTab>,
    selectedId: Int,
    onSelectTab: (Int) -> Unit,
    searchSelected: Boolean,
    searchContentDescription: String,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.height(60.dp)
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (tab in tabs) {
                    val selected = tab.id == selectedId
                    val interactionSource = remember(tab.id) { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.94f else 1f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
                        label = "navScale"
                    )
                    val bg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        animationSpec = KodaMotion.effectsSpring(),
                        label = "navBg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = KodaMotion.effectsSpring(),
                        label = "navFg"
                    )
                    val horizontalPad by animateDpAsState(
                        targetValue = if (selected) 16.dp else 13.dp,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                        label = "navPad"
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tab.id)
                        },
                        shape = CircleShape,
                        color = bg,
                        interactionSource = interactionSource,
                        modifier = Modifier
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = horizontalPad),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = fg,
                                modifier = Modifier.size(22.dp)
                            )
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn(tween(150)) + expandHorizontally(
                                    spring(dampingRatio = 0.74f, stiffness = 420f)
                                ),
                                exit = fadeOut(tween(110)) + shrinkHorizontally(
                                    spring(dampingRatio = 0.8f, stiffness = 480f)
                                )
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = fg,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val searchInteraction = remember { MutableInteractionSource() }
        val searchPressed by searchInteraction.collectIsPressedAsState()
        val searchCorner by animateDpAsState(
            targetValue = when {
                searchPressed -> 18.dp
                searchSelected -> 20.dp
                else -> 30.dp
            },
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 480f),
            label = "searchCorner"
        )
        val searchScale by animateFloatAsState(
            targetValue = if (searchPressed) 0.92f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
            label = "searchScale"
        )
        val searchBg by animateColorAsState(
            targetValue = if (searchSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            animationSpec = KodaMotion.effectsSpring(),
            label = "searchBg"
        )
        val searchFg by animateColorAsState(
            targetValue = if (searchSelected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            animationSpec = KodaMotion.effectsSpring(),
            label = "searchFg"
        )
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSearchClick()
            },
            shape = RoundedCornerShape(searchCorner),
            color = searchBg,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            interactionSource = searchInteraction,
            modifier = Modifier
                .size(60.dp)
                .graphicsLayer {
                    scaleX = searchScale
                    scaleY = searchScale
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = searchContentDescription,
                    tint = searchFg,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

@Immutable
data class ExpressiveActionButton(
    val icon: ImageVector,
    val contentDescription: String,
    val label: String? = null,
    val weight: Float = 1f,
    val isPrimary: Boolean = false,
    val isActive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
fun ExpressiveConnectedButtonGroup(
    items: List<ExpressiveActionButton>,
    modifier: Modifier = Modifier,
    height: Dp = 54.dp,
    gap: Dp = 3.dp,
    outerCorner: Dp = 28.dp,
    innerCorner: Dp = 8.dp,
    pressedInnerCorner: Dp = 16.dp
) {
    if (items.isEmpty()) return
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isFirst = index == 0
            val isLast = index == items.lastIndex
            val interactionSource = remember(index, item.contentDescription) { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()

            LaunchedEffect(pressed) {
                if (pressed && item.enabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }

            val animatedWeight by animateFloatAsState(
                targetValue = if (pressed && item.enabled) item.weight * 1.16f else item.weight,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
                label = "btnWeight_$index"
            )
            val innerRadius by animateDpAsState(
                targetValue = if ((pressed || item.isActive) && item.enabled) pressedInnerCorner else innerCorner,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "btnCorner_$index"
            )
            val shape = RoundedCornerShape(
                topStart = if (isFirst) outerCorner else innerRadius,
                bottomStart = if (isFirst) outerCorner else innerRadius,
                topEnd = if (isLast) outerCorner else innerRadius,
                bottomEnd = if (isLast) outerCorner else innerRadius
            )
            val bg = when {
                item.isPrimary && item.isActive -> MaterialTheme.colorScheme.primary
                item.isPrimary -> MaterialTheme.colorScheme.primary
                item.isActive -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.secondaryContainer
            }
            val fg = when {
                item.isPrimary -> MaterialTheme.colorScheme.onPrimary
                item.isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSecondaryContainer
            }
            val alpha = if (item.enabled) 1f else 0.38f

            Surface(
                onClick = item.onClick,
                enabled = item.enabled,
                shape = shape,
                color = bg.copy(alpha = bg.alpha * alpha),
                contentColor = fg.copy(alpha = fg.alpha * alpha),
                interactionSource = interactionSource,
                modifier = Modifier
                    .weight(animatedWeight)
                    .fillMaxHeight()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.contentDescription,
                        modifier = Modifier.size(if (item.isPrimary) 24.dp else 22.dp)
                    )
                    if (!item.label.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpressiveIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    tonal: Boolean = false,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp,
    containerColor: Color = Color.Unspecified,
    activeContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = Color.Unspecified,
    activeContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 520f),
        label = "expIconScale"
    )
    val corner by animateDpAsState(
        targetValue = if ((pressed || active) && enabled) 12.dp else size / 2,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "expIconCorner"
    )
    val targetBg = when {
        active -> activeContainerColor
        pressed && !tonal -> MaterialTheme.colorScheme.surfaceContainerHighest
        tonal -> if (containerColor != Color.Unspecified) containerColor else MaterialTheme.colorScheme.surfaceContainerHigh
        else -> if (containerColor != Color.Unspecified) containerColor else Color.Transparent
    }
    val targetFg = when {
        active -> activeContentColor
        contentColor != Color.Unspecified -> contentColor
        tonal -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg by animateColorAsState(targetValue = targetBg, animationSpec = KodaMotion.effectsSpring(), label = "expIconBg")
    val fg by animateColorAsState(targetValue = targetFg, animationSpec = KodaMotion.effectsSpring(), label = "expIconFg")
    val alpha = if (enabled) 1f else 0.38f

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(corner),
        color = bg.copy(alpha = bg.alpha * alpha),
        contentColor = fg.copy(alpha = fg.alpha * alpha),
        interactionSource = interactionSource,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun ExpressiveFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 500f),
        label = "chipScale"
    )
    val corner by animateDpAsState(
        targetValue = if (selected || pressed) 12.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "chipCorner"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = KodaMotion.effectsSpring(),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = KodaMotion.effectsSpring(),
        label = "chipFg"
    )

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = fg,
        interactionSource = interactionSource,
        modifier = modifier
            .height(38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Immutable
data class ExpressiveSegment(
    val label: String,
    val selected: Boolean,
    val icon: ImageVector? = null,
    val onClick: () -> Unit
)

@Composable
fun ExpressiveSegmentedRow(
    segments: List<ExpressiveSegment>,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp
) {
    if (segments.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val outerCorner = height / 2

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { index, segment ->
            val isFirst = index == 0
            val isLast = index == segments.lastIndex
            val interactionSource = remember(index, segment.label) { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()

            val weight by animateFloatAsState(
                targetValue = if (pressed) 1.10f else 1f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 480f),
                label = "segWeight_$index"
            )
            val innerCorner by animateDpAsState(
                targetValue = if (segment.selected || pressed) 14.dp else 6.dp,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 500f),
                label = "segCorner_$index"
            )
            val shape = RoundedCornerShape(
                topStart = if (isFirst) outerCorner else innerCorner,
                bottomStart = if (isFirst) outerCorner else innerCorner,
                topEnd = if (isLast) outerCorner else innerCorner,
                bottomEnd = if (isLast) outerCorner else innerCorner
            )
            val bg by animateColorAsState(
                targetValue = if (segment.selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = KodaMotion.effectsSpring(),
                label = "segBg_$index"
            )
            val fg by animateColorAsState(
                targetValue = if (segment.selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = KodaMotion.effectsSpring(),
                label = "segFg_$index"
            )

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    segment.onClick()
                },
                shape = shape,
                color = bg,
                contentColor = fg,
                interactionSource = interactionSource,
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    if (segment.icon != null) {
                        Icon(
                            imageVector = segment.icon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = segment.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (segment.selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ExpressiveSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            delay(60)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (value.isNotEmpty()) {
                    ExpressiveIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = null,
                        onClick = { onValueChange("") },
                        size = 36.dp,
                        iconSize = 18.dp
                    )
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )
    }
}

@Composable
fun LikedArtworkTile(
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFF1F62), Color(0xFFFF6F91), Color(0xFFFF9EBB)),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                )
                val upperWave = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.62f, 0f)
                    cubicTo(w * 0.42f, h * 0.28f, w * 0.78f, h * 0.48f, w * 0.56f, h * 0.78f)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = upperWave, color = Color(0xFFE0115F).copy(alpha = 0.55f))
                val lowerWave = Path().apply {
                    moveTo(w, h * 0.34f)
                    cubicTo(w * 0.72f, h * 0.46f, w * 0.58f, h * 0.80f, w * 0.32f, h)
                    lineTo(w, h)
                    close()
                }
                drawPath(path = lowerWave, color = Color(0xFFFFB6C9).copy(alpha = 0.65f))
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color(0xFF6B0628),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun Top100ArtworkTile(
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF00C853), Color(0xFF69F0AE), Color(0xFFB2FF59)),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                )
                val wave = Path().apply {
                    moveTo(0f, h * 0.18f)
                    cubicTo(w * 0.28f, h * 0.04f, w * 0.45f, h * 0.42f, w * 0.74f, h * 0.20f)
                    cubicTo(w * 0.88f, h * 0.10f, w * 0.96f, h * 0.22f, w, h * 0.32f)
                    lineTo(w, 0f)
                    lineTo(0f, 0f)
                    close()
                }
                drawPath(path = wave, color = Color(0xFF00B248).copy(alpha = 0.45f))
                val lowerArc = Path().apply {
                    moveTo(0f, h * 0.68f)
                    cubicTo(w * 0.30f, h * 0.56f, w * 0.62f, h * 0.90f, w, h * 0.56f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = lowerArc, color = Color(0xFFCCFF90).copy(alpha = 0.50f))
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
            contentDescription = null,
            tint = Color(0xFF05381A),
            modifier = Modifier.size(iconSize)
        )
    }
}
