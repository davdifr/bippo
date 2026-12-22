package app.badgecheck.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import java.time.LocalTime

/** Picks a time from the keyboard: on a narrow screen it takes less room than the dial. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(
    title: String,
    time: LocalTime,
    onClose: () -> Unit,
    onSave: (LocalTime) -> Unit,
) {
    val status = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { TimeInput(status) },
        confirmButton = { TextButton({ onSave(LocalTime.of(status.hour, status.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClose) { Text("Annulla") } },
    )
}
