package app.badgecheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val hairline: BorderStroke
    @Composable get() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/** Lets screen readers jump from one title to the next. */
fun Modifier.asHeading() = semantics { heading() }

/** Screen readers say the text when it changes, without moving there. */
fun Modifier.announced() = semantics { liveRegion = LiveRegionMode.Polite }

/** The filled pill: only one per screen. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, active: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled = active) { Text(text) }

/** The widget's grey pill. [tight] leaves the text more room when several share a row. */
@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, active: Boolean = true, tight: Boolean = false, onClick: () -> Unit) =
    FilledTonalButton(
        onClick,
        modifier.heightIn(min = 52.dp),
        enabled = active,
        contentPadding = if (tight) PaddingValues(8.dp) else ButtonDefaults.ContentPadding,
    ) { Text(text, textAlign = TextAlign.Center) }

/** A text button under a paragraph or a title: its label lines up with the text above, not with its own padding. */
@Composable
fun TextLink(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.offset(x = -ButtonDefaults.TextButtonContentPadding.calculateLeftPadding(LayoutDirection.Ltr))) { Text(text) }

/** Round button with a single symbol: [description] is what TalkBack reads. */
@Composable
fun RoundButton(symbol: String, description: String, active: Boolean = true, onClick: () -> Unit) =
    FilledTonalIconButton(
        onClick,
        Modifier.size(48.dp).semantics { contentDescription = description },
        enabled = active,
    ) { Text(symbol, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) }

@Composable
fun SectionCard(content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp), Arrangement.spacedBy(20.dp), content = content) }

/** Choice between a few items in a pill-shaped tray. */
@Composable
fun <T> SegmentedPicker(items: List<T>, choice: T, name: (T) -> String, onSelect: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), CircleShape, colors.surfaceVariant) {
        Row(Modifier.height(IntrinsicSize.Min).padding(4.dp).selectableGroup()) {
            items.forEach { item ->
                val active = item == choice
                Surface(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(active, role = Role.RadioButton) { onSelect(item) },
                    CircleShape,
                    if (active) colors.surfaceBright else Color.Transparent,
                    if (active) colors.onSurface else colors.onSurfaceVariant,
                    border = hairline.takeIf { active },
                ) {
                    Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 4.dp), Alignment.Center) {
                        Text(name(item), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}
