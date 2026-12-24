package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.badgeApp
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.Mine
import app.badgecheck.domain.NUGGET_PARTS
import app.badgecheck.domain.balance
import app.badgecheck.domain.nuggetCount
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The nuggets found up to [today]; null while the history is loading. */
@Composable
fun currentMine(today: LocalDate): Mine? {
    val app = LocalContext.current.badgeApp
    val mine by remember(today) { app.timeClock.mine(today) }.collectAsStateWithLifecycle(null)
    return mine
}

/** Next to the date on the Today screen: how many there are, and the way into the collection. */
@Composable
fun NuggetButton(today: LocalDate, onOpen: () -> Unit) {
    val app = LocalContext.current.badgeApp
    val prefs = app.settings.flow.collectAsStateWithLifecycle(null).value ?: return
    val mine = currentMine(today) ?: return
    val balance = prefs.balance(mine.nuggets)
    val description = "${nuggetCount(balance)}, apri la collezione"
    Surface(onOpen, Modifier.semantics { contentDescription = description }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp).clearAndSetSemantics {},
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            PixelImage(NUGGET, 3.dp)
            Text("$balance", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** What nuggets are for. The scene above shows at once what is bought or put away. Back or the Today tab close it. */
@Composable
fun CollectionScreen(today: LocalDate) {
    val app = LocalContext.current.badgeApp
    val prefs = app.settings.flow.collectAsStateWithLifecycle(null).value ?: return
    val mine = currentMine(today) ?: return
    val balance = prefs.balance(mine.nuggets)
    // Side by side, the button would leave the names so little room that they break mid-word.
    val largeText = LocalDensity.current.fontScale >= 1.3f
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 12.dp, 24.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Text("Collezione", Modifier.asHeading(), style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PixelImage(NUGGET, 6.dp)
                Text(nuggetCount(balance), style = MaterialTheme.typography.titleLarge)
            }
            Text(
                (if (mine.today) "Una l’hai trovata oggi. " else "") +
                    "La mascotte ne trova una per ogni giornata conclusa, lunga o corta. Anche ferie e assenze contano. " +
                    "Ogni bicchiere d’acqua ne vale una parte, fino a una al giorno." +
                    if (mine.parts > 0) " Della prossima ne hai già il ${mine.parts * 100 / NUGGET_PARTS}%." else "",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionCard {
                Decoration.entries.forEach { decoration ->
                    val owned = decoration in prefs.owned
                    val hidden = decoration in prefs.hidden
                    val button = @Composable {
                        if (owned) {
                            SecondaryButton(if (hidden) "Mostra" else "Metti via") {
                                app.scope.launch {
                                    app.settings.edit { it.copy(hidden = if (hidden) it.hidden - decoration else it.hidden + decoration) }
                                }
                            }
                        } else {
                            SecondaryButton("Prendi", active = balance >= decoration.price) {
                                app.scope.launch { app.timeClock.buy(decoration) }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(40.dp), Alignment.Center) { PixelImage(decoration.art, 4.dp) }
                        Column(Modifier.weight(1f)) {
                            Text(decoration.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    !owned -> nuggetCount(decoration.price)
                                    hidden -> "Da parte"
                                    else -> "In mostra"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (largeText) button()
                        }
                        if (!largeText) button()
                    }
                }
            }
        }
    }
}
