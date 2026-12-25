package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.badgecheck.domain.NextGlass
import app.badgecheck.domain.duration
import app.badgecheck.domain.glassCount
import app.badgecheck.domain.text
import java.time.Duration
import java.time.LocalDateTime

/** The least there is between two glasses, in their own pixels. */
private const val GLASS_GAP = 3

/** How large a pixel of a glass can be, in dp: eight fit a narrow phone, four do not look lost on a wide one. */
private val GLASS_PIXELS = 3..5

/**
 * The glasses of today. Past the goal they still count, but the row does not grow. When it is time to drink the card says
 * so in the colour of the titles, and its button is the filled one if it [mayCall]: no other button on the screen does.
 */
@Composable
fun WaterSection(glasses: Int, goal: Int, next: NextGlass, now: LocalDateTime, mayCall: Boolean, onDrink: () -> Unit, onUndo: () -> Unit) = SectionCard {
    val due = next == NextGlass.Now
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Acqua", Modifier.weight(1f).asHeading(), style = MaterialTheme.typography.titleMedium)
        Text("${glassCount(glasses, goal)} bicchieri", Modifier.announced(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        // From one edge of the card to the other, under the title and the count: as large as leaves about half a glass between two.
        val pixel = (maxWidth / (goal * GLASS_FULL.width + (goal - 1) * GLASS_GAP)).value.toInt().coerceIn(GLASS_PIXELS).dp
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            // Those still to drink are only a place in the row, in the colour of the lines.
            repeat(goal) { if (it < glasses) PixelImage(GLASS_FULL, pixel) else PixelImage(GLASS_EMPTY, pixel, tint = MaterialTheme.colorScheme.outlineVariant) }
        }
    }
    Text(
        when (next) {
            NextGlass.Now -> "È ora di bere."
            is NextGlass.At -> "Il prossimo alle ${next.moment.toLocalTime().text()}, tra ${duration(minutesUntil(now, next.moment))}."
            NextGlass.Tomorrow -> "Per oggi basta così, si riprende domani."
            NextGlass.Done -> "Obiettivo di oggi raggiunto."
            NextGlass.Free -> "Oggi nessun promemoria: bevi quando vuoi."
        },
        // Not in pink: on this screen that is the time to leave.
        color = if (due) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        style = if (due) MaterialTheme.typography.titleLarge else LocalTextStyle.current,
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (due && mayCall) PrimaryButton("Ho bevuto", onClick = onDrink) else SecondaryButton("Ho bevuto", onClick = onDrink)
        if (glasses > 0) TextButton(onUndo) { Text("Togli l’ultimo") }
    }
}

/** Rounded up: "tra 0:00" would mean now. */
private fun minutesUntil(now: LocalDateTime, moment: LocalDateTime): Int = ((Duration.between(now, moment).seconds + 59) / 60).toInt()
