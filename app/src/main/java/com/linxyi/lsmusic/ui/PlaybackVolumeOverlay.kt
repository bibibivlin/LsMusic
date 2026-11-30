package com.linxyi.lsmusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.playback.PlaybackVolumeLevel
import com.linxyi.lsmusic.playback.VolumeDirection
import kotlin.math.roundToInt

internal data class PlaybackVolumeFeedback(
    val player: UiText?,
    val level: PlaybackVolumeLevel? = null,
    val error: UiText? = null,
)

@Composable
internal fun PlaybackVolumeOverlay(
    feedback: PlaybackVolumeFeedback?,
    onAdjust: (VolumeDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastFeedback by remember { mutableStateOf(feedback) }
    if (feedback != null) SideEffect { lastFeedback = feedback }
    val slideDistance = with(LocalDensity.current) { 8.dp.roundToPx() }
    AnimatedVisibility(
        visible = feedback != null,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { slideDistance },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { slideDistance },
    ) {
        (feedback ?: lastFeedback)?.let { VolumePanel(it, onAdjust) }
    }
}

@Composable
private fun VolumePanel(feedback: PlaybackVolumeFeedback, onAdjust: (VolumeDirection) -> Unit) {
    val resources = LocalResources.current
    val level = feedback.level
    val progress by animateFloatAsState(level?.fraction ?: 0f, tween(150), label = "volume level")
    val colors = MaterialTheme.colorScheme
    val title = feedback.player?.resolve(resources) ?: stringResource(R.string.playback_volume)
    Surface(
        modifier = Modifier.widthIn(max = 336.dp).fillMaxWidth().testTag("playback-volume-feedback"),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (level?.value == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = colors.primary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (level != null) {
                        Text(
                            stringResource(R.string.playback_volume_percent, (level.fraction * 100).roundToInt()),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary,
                            maxLines = 1,
                        )
                    }
                }
                if (level == null) {
                    Text(
                        feedback.error?.resolve(resources) ?: stringResource(R.string.playback_volume_reading),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (feedback.error != null) colors.error else colors.onSurfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clearAndSetSemantics {},
                    )
                }
            }
            if (level != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = { onAdjust(VolumeDirection.LOWER) },
                        enabled = level.value > level.range.first,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Remove, stringResource(R.string.playback_volume_lower))
                    }
                    FilledTonalIconButton(
                        onClick = { onAdjust(VolumeDirection.RAISE) },
                        enabled = level.value < level.range.last,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.playback_volume_raise))
                    }
                }
            }
        }
    }
}
