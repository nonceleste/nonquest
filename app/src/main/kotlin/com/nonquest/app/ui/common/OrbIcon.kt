package com.nonquest.app.ui.common

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nonquest.app.R
import com.nonquest.app.quests.formatCount
import kotlinx.coroutines.delay

private const val FRAMES = 9
private const val HOLD_FRAME = 0
private const val HOLD_MS = 1000L
private const val FRAME_MS = 50L
private const val LOOP_MS = HOLD_MS + (FRAMES - 1) * FRAME_MS

/** Discord's Orb. Every orb reads the same clock, so a long list shines together and costs one small picture. */
@Composable
fun OrbIcon(size: Dp, modifier: Modifier = Modifier) {
    val frames = ImageBitmap.imageResource(R.drawable.orb_frames)
    var frame by remember { mutableIntStateOf(HOLD_FRAME) }
    LaunchedEffect(Unit) {
        while (ValueAnimator.areAnimatorsEnabled()) {
            val time = SystemClock.uptimeMillis() % LOOP_MS
            val shining = time - HOLD_MS
            frame = if (shining < 0) HOLD_FRAME else (HOLD_FRAME + 1 + (shining / FRAME_MS).toInt()) % FRAMES
            delay(if (shining < 0) -shining else FRAME_MS - shining % FRAME_MS)
        }
    }
    Canvas(modifier.size(size)) {
        val side = frames.height
        drawImage(
            frames,
            srcOffset = IntOffset(frame * side, 0),
            srcSize = IntSize(side, side),
            dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = FilterQuality.Medium
        )
    }
}

@Composable
fun OrbBalance(orbs: Int) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OrbIcon(20.dp)
        Text(formatCount(orbs), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}
