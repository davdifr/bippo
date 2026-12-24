package app.badgecheck.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.badgecheck.domain.HourBank
import java.time.LocalDate

/** How many days to review are shown at once. */
private const val MAX_DAYS = 3

/** The hours built up, read-only: the total updates itself at every clock-out. */
@Composable
fun HourBankSection(hourBank: HourBank, onReview: (LocalDate) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text("Contatore ore", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
            Text(hourBank.text, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.displaySmall)
            Text(
                when {
                    hourBank.minutes > 0 -> "Ore in più: puoi uscire prima."
                    hourBank.minutes < 0 -> "Ore da recuperare."
                    else -> "In pari."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hourBank.toReview.isNotEmpty()) {
                Text("Conto incerto: alcuni orari sono stimati.", Modifier.padding(top = 12.dp))
                hourBank.toReview.takeLast(MAX_DAYS).forEach { date ->
                    TextButton({ onReview(date) }) { Text("Controlla ${date.format(DATE)}") }
                }
            }
        }
    }
}
