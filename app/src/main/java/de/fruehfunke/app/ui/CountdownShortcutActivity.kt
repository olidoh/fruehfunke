package de.fruehfunke.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.fruehfunke.app.alarm.CountdownShortcuts
import de.fruehfunke.app.alarm.Countdowns
import de.fruehfunke.app.ui.theme.FruehfunkeTheme
import de.fruehfunke.app.util.TimeText

/**
 * Unsichtbare Aktivität hinter den Countdown-Symbolen:
 * - START_COUNTDOWN (Tipp auf ein Symbol): Countdown starten, kurze Meldung, sofort wieder weg
 * - CREATE_SHORTCUT (Widget-Liste → „Countdown-Symbol“): Dauer auswählen und Symbol zurückgeben
 */
class CountdownShortcutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            Intent.ACTION_CREATE_SHORTCUT -> setContent {
                FruehfunkeTheme {
                    ShortcutPicker(
                        onDismiss = { setResult(Activity.RESULT_CANCELED); finish() },
                        onPick = { m ->
                            val result = CountdownShortcuts.resultIntent(this, m)
                            setResult(if (result != null) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
                            finish()
                        },
                    )
                }
            }

            else -> {
                val minutes = intent?.getIntExtra(CountdownShortcuts.EXTRA_MINUTES, 0) ?: 0
                if (minutes in 1..1440) {
                    val alarm = Countdowns.start(this, minutes)
                    Toast.makeText(
                        this,
                        "Countdown ${Countdowns.label(minutes)} – klingelt um ${TimeText.time(this, alarm.exactAt)}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                finish()
            }
        }
    }
}

private val PICKER_PRESETS = listOf(1, 2, 3, 5, 10, 15, 20, 30, 45, 60, 90, 120)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutPicker(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var selected by remember { mutableIntStateOf(5) }
    var custom by remember { mutableStateOf("") }
    val minutes = custom.toIntOrNull()?.takeIf { it in 1..1440 } ?: selected
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Timer, contentDescription = null) },
        title = { Text("Countdown-Symbol") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ein Tipp auf das Symbol startet den Countdown sofort.")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PICKER_PRESETS.forEach { m ->
                        FilterChip(
                            selected = custom.isEmpty() && selected == m,
                            onClick = { selected = m; custom = "" },
                            label = { Text(Countdowns.label(m)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { v -> custom = v.filter { it.isDigit() }.take(4) },
                    label = { Text("Eigene Minuten") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Klingelt mit dem Weckton, der zuletzt im Countdown-Dialog der App gewählt wurde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPick(minutes) }) { Text("Ablegen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
