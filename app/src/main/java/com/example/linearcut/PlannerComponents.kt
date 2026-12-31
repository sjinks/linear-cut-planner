@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal val PageInset = 16.dp
internal val CardInset = 16.dp
internal val SectionGap = 12.dp
internal val ActionGap = 8.dp

@Composable internal fun SectionHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable internal fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(CardInset), verticalArrangement = Arrangement.spacedBy(SectionGap)) {
            SectionHeading(title)
            content()
        }
    }
}

@Composable internal fun MessagePanel(message: String, dismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = CardInset, vertical = ActionGap)) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("message-text").semantics { liveRegion = LiveRegionMode.Polite }
            )
            StartTextAction(stringResource(R.string.ui_dismiss), dismiss, Modifier.testTag("message-action"))
        }
    }
}

/** Large text actions use the full available width instead of competing for a row. */
@Composable internal fun ResponsiveActions(equalWidth: Boolean = false, content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (LocalDensity.current.fontScale >= 1.3f || maxWidth < 260.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(ActionGap)) { content(Modifier.fillMaxWidth()) }
        } else if (equalWidth) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                content(Modifier.weight(1f))
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ActionGap),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                content(Modifier)
            }
        }
    }
}

/** Keep the visible label aligned with adjacent text, without reducing its tap target. */
@Composable internal fun StartTextAction(label: String, onClick: () -> Unit, labelModifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
    ) {
        Text(label, modifier = Modifier.fillMaxWidth().then(labelModifier))
    }
}

/**
 * A choice control with a minimum 48dp actual semantic/clickable surface.
 * Material FilterChip's compact inner bounds can expose a shorter touch
 * target to accessibility even when its outer layout modifier is taller.
 */
@Composable internal fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (!enabled) {
        colors.onSurface.copy(alpha = .38f)
    } else if (selected) {
        colors.onSecondaryContainer
    } else {
        colors.onSurfaceVariant
    }
    Surface(
        modifier = modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, enabled = enabled, role = role),
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.secondaryContainer else colors.surface,
        contentColor = foreground,
        border = BorderStroke(1.dp, if (enabled) colors.outline else colors.outline.copy(alpha = .38f))
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge, content = label)
        }
    }
}

@Composable internal fun LabeledCheckbox(checked: Boolean, changed: (Boolean) -> Unit, label: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 48.dp
        ).toggleable(checked, role = Role.Checkbox, onValueChange = changed),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}
