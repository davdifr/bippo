package app.badgecheck.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import app.badgecheck.domain.BEFORE_NEWS
import app.badgecheck.domain.LATEST_NEWS
import app.badgecheck.domain.RELEASES
import app.badgecheck.domain.Release
import app.badgecheck.domain.newsSince

/** Kept with the guide, and like it left out of the backup: on a new phone there is nothing new to tell. */
private const val PREFERENCES = "guida"
private const val NEWS_SEEN = "novita"

/** The last version whose news were read; null for whoever has not even been through the guide. */
private fun Context.newsSeen(): Int? {
    val preferences = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    return if (preferences.contains(NEWS_SEEN)) preferences.getInt(NEWS_SEEN, 0) else BEFORE_NEWS.takeIf { guideSeen() }
}

fun Context.markNewsSeen() = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit { putInt(NEWS_SEEN, LATEST_NEWS) }

/** On Today, once after an update: what changed, until it is put away. */
@Composable
fun NewsNotice() {
    val context = LocalContext.current
    var unseen by remember { mutableStateOf(newsSince(context.newsSeen())) }
    val latest = unseen.firstOrNull() ?: return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Novità della ${latest.name}", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
            NewsList(unseen.flatMap { it.news })
            TextLink("Ho capito") {
                context.markNewsSeen()
                unseen = emptyList()
            }
        }
    }
}

/** In the settings, for whoever wants to read them again. */
@Composable
fun LatestNews() {
    val latest: Release = RELEASES.last()
    SectionCard {
        Text("Novità della ${latest.name}", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
        NewsList(latest.news)
    }
}

@Composable
private fun NewsList(news: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    news.forEach { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // TalkBack reads the lines one after the other: the dot would only be noise.
            Text("•", Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(line, Modifier.weight(1f))
        }
    }
}
