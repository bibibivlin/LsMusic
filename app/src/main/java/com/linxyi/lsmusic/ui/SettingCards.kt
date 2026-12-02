package com.linxyi.lsmusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

private val SettingCardShape = RoundedCornerShape(26.dp)
private val SettingSegmentShape = ShapeDefaults.ExtraSmall
private val SettingLastSegmentShape = SettingCardShape.copy(
    topStart = SettingSegmentShape.topStart,
    topEnd = SettingSegmentShape.topEnd,
)

@Composable
internal fun SettingCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    shape: Shape = SettingCardShape,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
internal fun SwitchSettingCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = SettingCardShape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(containerColor),
    descriptionColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = descriptionColor)
            }
            Spacer(Modifier.width(16.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
internal fun ExpandableSettingsGroup(
    title: String,
    description: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    parentModifier: Modifier = Modifier,
    children: @Composable (enabled: Boolean, middleShape: Shape, lastShape: Shape) -> Unit,
) {
    val motion = MotionScheme.standard()
    val colors = MaterialTheme.colorScheme
    val transition = updateTransition(expanded, label = "Settings group")
    val cornerFraction by transition.animateFloat({ motion.defaultSpatialSpec() }, label = "Parent corners") {
        if (it) 1f else 0f
    }
    val parentShape = remember(cornerFraction) {
        val bottomCorner = object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float = lerp(
                SettingCardShape.bottomStart.toPx(shapeSize, density),
                SettingSegmentShape.bottomStart.toPx(shapeSize, density),
                cornerFraction.coerceIn(0f, 1f),
            )
        }
        SettingCardShape.copy(bottomStart = bottomCorner, bottomEnd = bottomCorner)
    }
    val containerColor by transition.animateColor({ motion.defaultEffectsSpec() }, label = "Parent container") {
        if (it) colors.secondaryContainer else colors.surfaceContainer
    }
    val contentColor by transition.animateColor({ motion.defaultEffectsSpec() }, label = "Parent title") {
        if (it) colors.onSecondaryContainer else colors.onSurface
    }
    val descriptionColor by transition.animateColor({ motion.defaultEffectsSpec() }, label = "Parent description") {
        if (it) colors.onSecondaryContainer else colors.onSurfaceVariant
    }
    val gap = ListItemDefaults.SegmentedGap

    Column(modifier.fillMaxWidth()) {
        SwitchSettingCard(
            title = title,
            description = description,
            checked = expanded,
            onCheckedChange = onExpandedChange,
            modifier = parentModifier,
            shape = parentShape,
            containerColor = containerColor,
            contentColor = contentColor,
            descriptionColor = descriptionColor,
        )
        transition.AnimatedVisibility(
            visible = { it },
            enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) +
                fadeIn(motion.slowEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) +
                fadeOut(motion.slowEffectsSpec()),
        ) {
            val childSemantics = if (expanded) Modifier else Modifier.clearAndSetSemantics { hideFromAccessibility() }
            Column(
                // The first gap enters and exits with the child segments.
                modifier = childSemantics.fillMaxWidth().padding(top = gap),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                children(expanded, SettingSegmentShape, SettingLastSegmentShape)
            }
        }
    }
}
