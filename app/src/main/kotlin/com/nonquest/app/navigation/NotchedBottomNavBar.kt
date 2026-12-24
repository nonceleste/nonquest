package com.nonquest.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.pressClickable
import kotlin.math.roundToInt

internal val NotchedBarSurfaceHeight = 66.dp
private val NotchedHeadroom = 28.dp
private val CenterOrbSize = 54.dp

internal data class NavBarTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val marked: Boolean = false
)

@Composable
internal fun NotchedBottomNavBar(
    items: List<NavBarTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onCenterAction: () -> Unit,
    onCenterActionPositioned: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val barColor = MaterialTheme.colorScheme.surfaceContainer
    val borderColor = if (isLight) MaterialTheme.colorScheme.outlineVariant else Color.Transparent
    val orbColor = MaterialTheme.colorScheme.primary
    val orbIconColor = MaterialTheme.colorScheme.onPrimary
    val activeColor = MaterialTheme.colorScheme.tertiary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    val mid = items.size / 2
    val leftItems = items.take(mid)
    val rightItems = items.drop(mid)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(NotchedBarSurfaceHeight + NotchedHeadroom)
        ) {
            val headroomPx = with(density) { NotchedHeadroom.toPx() }
            val notchHalfPx = with(density) { 60.dp.toPx() }
            val notchDepthPx = with(density) { 36.dp.toPx() }
            val orbSizePx = with(density) { CenterOrbSize.toPx() }
            val centerX = with(density) { maxWidth.toPx() / 2f }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val topY = headroomPx
                val leftStart = (centerX - notchHalfPx).coerceAtLeast(0f)
                val rightEnd = (centerX + notchHalfPx).coerceAtMost(w)
                val c1 = notchHalfPx * 0.44f
                val c2 = notchHalfPx * 0.48f

                val fillPath = Path().apply {
                    moveTo(0f, topY)
                    lineTo(leftStart, topY)
                    cubicTo(
                        leftStart + c1, topY,
                        centerX - c2, topY + notchDepthPx,
                        centerX, topY + notchDepthPx
                    )
                    cubicTo(
                        centerX + c2, topY + notchDepthPx,
                        rightEnd - c1, topY,
                        rightEnd, topY
                    )
                    lineTo(w, topY)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = fillPath, color = barColor)

                if (borderColor != Color.Transparent) {
                    val strokePath = Path().apply {
                        moveTo(0f, topY)
                        lineTo(leftStart, topY)
                        cubicTo(
                            leftStart + c1, topY,
                            centerX - c2, topY + notchDepthPx,
                            centerX, topY + notchDepthPx
                        )
                        cubicTo(
                            centerX + c2, topY + notchDepthPx,
                            rightEnd - c1, topY,
                            rightEnd, topY
                        )
                        lineTo(w, topY)
                    }
                    drawPath(
                        path = strokePath,
                        color = borderColor,
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                }
            }

            val orbX = (centerX - orbSizePx / 2f).roundToInt()
            val orbY = (headroomPx - orbSizePx * 0.50f).roundToInt()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(orbX, orbY) }
                    .size(CenterOrbSize)
                    .onGloballyPositioned { onCenterActionPositioned(it.boundsInRoot()) }
                    .clip(CircleShape)
                    .background(orbColor)
                    .pressClickable(haptic = true, onClick = onCenterAction)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = tr("Add profile"),
                    tint = orbIconColor,
                    modifier = Modifier.size(28.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(NotchedBarSurfaceHeight)
                    .selectableGroup()
            ) {
                leftItems.forEachIndexed { localIdx, item ->
                    NavTabSlot(
                        item = item,
                        selected = localIdx == safeIndex,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor,
                        onClick = { onSelect(localIdx) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.weight(1.12f))

                rightItems.forEachIndexed { localIdx, item ->
                    val realIdx = mid + localIdx
                    NavTabSlot(
                        item = item,
                        selected = realIdx == safeIndex,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor,
                        onClick = { onSelect(realIdx) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(barColor)
                .navigationBarsPadding()
        )
    }
}

@Composable
private fun NavTabSlot(
    item: NavBarTabItem,
    selected: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = if (selected) activeColor else inactiveColor,
        animationSpec = tween(Motion.Short),
        label = "navTabTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "navTabScale"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(top = 4.dp, bottom = 6.dp)
    ) {
        Box {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(23.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            if (item.marked) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(9.dp).clip(CircleShape).background(activeColor)
                        .semantics { contentDescription = tr("New version available") }
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        val density = LocalDensity.current
        // The bar has a fixed height and narrow slots, so its labels stop growing before they would be cut off.
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
