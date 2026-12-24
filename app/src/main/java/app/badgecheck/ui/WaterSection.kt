package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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

/** The glasses of today. Past the goal they still count, but the row does not grow. */
@Composable
fun WaterSection(glasses: Int, goal: Int, next: NextGlass, now: LocalDateTime, onDrink: () -> Unit, onUndo: () -> Unit) = SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Acqua", Modifier.weight(1f).asHeading(), style = MaterialTheme.typography.titleMedium)
        Text("${glassCount(glasses, goal)} bicchieri", Modifier.announced(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(14.dp), Arrangement.spacedBy(10.dp)) {
        repeat(goal) { PixelImage(if (it < glasses) GLASS_FULL else GLASS_EMPTY, 4.dp) }
    }
    Text(
        when (next) {
            NextGlass.Now -> "È ora di bere."
            is NextGlass.At -> "Il prossimo alle ${next.moment.toLocalTime().text()}, tra ${duration(minutesUntil(now, next.moment))}."
            NextGlass.Tomorrow -> "Per oggi basta così, si riprende domani."
            NextGlass.Done -> "Obiettivo di oggi raggiunto."
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        SecondaryButton("Ho bevuto", onClick = onDrink)
        if (glasses > 0) TextButton(onUndo) { Text("Togli l’ultimo") }
    }
}

/** Rounded up: "tra 0:00" would mean now. */
private fun minutesUntil(now: LocalDateTime, moment: LocalDateTime): Int = ((Duration.between(now, moment).seconds + 59) / 60).toInt()
