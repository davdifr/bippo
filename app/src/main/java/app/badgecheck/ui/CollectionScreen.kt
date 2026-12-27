package app.badgecheck.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.animationsEnabled
import app.badgecheck.badgeApp
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.Mine
import app.badgecheck.domain.Pastime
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

/** Next to the date on the Today screen: how many there are, and the way into the collection. The one [inFlight] is added when it arrives, with a little jump. */
@Composable
fun NuggetButton(today: LocalDate, inFlight: Boolean, onOpen: () -> Unit) {
    val app = LocalContext.current.badgeApp
    val prefs = app.settings.flow.collectAsStateWithLifecycle(null).value ?: return
    val mine = currentMine(today) ?: return
    val balance = prefs.balance(mine.nuggets - if (inFlight && mine.today) 1 else 0)
    val scale = remember { Animatable(1f) }
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(inFlight) {
        if (waiting && !inFlight && app.animationsEnabled) {
            scale.animateTo(1.25f, tween(90))
            scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
        }
        waiting = inFlight
    }
    val description = "${nuggetCount(balance)}, apri la collezione"
    Surface(onOpen, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }.semantics { contentDescription = description }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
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

/** What nuggets are for. The scene above shows at once what is bought or put away. Its button, Back or the Today tab close it. */
@Composable
fun CollectionScreen(today: LocalDate, onClose: () -> Unit) {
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
            Text("+1 a fine giornata, +1 con tutta l’acqua del giorno.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionCard {
                Text("Passatempi", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
                Text("Si alternano a quelli che ha già, nel tempo libero.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Pastime.entries.forEach { pastime ->
                    val away = pastime in prefs.pastimesAway
                    CollectionRow(
                        pastime.label, null, pastime.price, balance, largeText,
                        // Put away, it is still there to take out again.
                        state = if (pastime !in prefs.pastimes) null else if (away) "Riprendi" else "Metti via",
                        icon = { PixelImage(pastime.icon, 4.dp) },
                        onBuy = { app.timeClock.buy(pastime) },
                        onToggle = { app.timeClock.putAway(pastime, !away) },
                    )
                }
            }
            SectionCard {
                Text("Soprammobili", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
                Decoration.entries.forEach { decoration ->
                    val hidden = decoration in prefs.hidden
                    CollectionRow(
                        decoration.label, decoration.hint, decoration.price, balance, largeText,
                        state = if (decoration !in prefs.owned) null else if (hidden) "Mostra" else "Metti via",
                        icon = { PixelImage(decoration.icon, 4.dp, lava = prefs.lavaColor) },
                        onBuy = { app.timeClock.buy(decoration) },
                        onToggle = { app.settings.edit { it.copy(hidden = if (hidden) it.hidden - decoration else it.hidden + decoration) } },
                    )
                }
            }
            SecondaryButton("Torna a Oggi", Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}

/** One thing to take: its [price] until it is bought, then [state], what its button does with it. */
@Composable
private fun CollectionRow(
    label: String,
    hint: String?,
    price: Int,
    balance: Int,
    largeText: Boolean,
    state: String?,
    icon: @Composable () -> Unit,
    onBuy: suspend () -> Unit,
    onToggle: suspend () -> Unit,
) {
    val app = LocalContext.current.badgeApp
    val button = @Composable {
        if (state != null) SecondaryButton(state) { app.scope.launch { onToggle() } }
        else SecondaryButton("Prendi", active = balance >= price) { app.scope.launch { onBuy() } }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(40.dp), Alignment.Center) { icon() }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            hint?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            // Once bought, the button already tells whether it is out or put away.
            if (state == null) {
                Row(
                    Modifier.clearAndSetSemantics { contentDescription = nuggetCount(price) },
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    PixelImage(NUGGET, 2.dp)
                    Text("$price", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (largeText) button()
        }
        if (!largeText) button()
    }
}
