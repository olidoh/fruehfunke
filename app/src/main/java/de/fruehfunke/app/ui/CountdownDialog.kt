package de.fruehfunke.app.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.fruehfunke.app.alarm.CountdownShortcuts
import de.fruehfunke.app.alarm.Countdowns
import de.fruehfunke.app.data.CountdownPrefs
import de.fruehfunke.app.data.CountdownSound
import de.fruehfunke.app.data.CountdownSoundKind
import de.fruehfunke.app.data.StationRepository
import de.fruehfunke.app.util.Sounds

private val PRESETS = listOf(3, 5, 10, 15, 20, 30, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CountdownDialog(onDismiss: () -> Unit, onStart: (Int, CountdownSound) -> Unit) {
    val context = LocalContext.current
    val last = remember { CountdownPrefs.minutes(context) }
    var selected by remember { mutableIntStateOf(last) }
    var custom by remember { mutableStateOf(if (last in PRESETS) "" else last.toString()) }
    var sound by remember { mutableStateOf(CountdownPrefs.sound(context)) }
    var showStationDialog by remember { mutableStateOf(false) }
    val stations by StationRepository.stations.collectAsStateWithLifecycle()
    val minutes = custom.toIntOrNull()?.takeIf { it in 1..1440 } ?: selected

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            sound = sound.copy(
                kind = CountdownSoundKind.TONE,
                ringtoneUri = uri?.toString(),
                ringtoneTitle = uri?.let { Sounds.ringtoneTitle(context, it) },
            )
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            sound = sound.copy(
                kind = CountdownSoundKind.TONE,
                ringtoneUri = uri.toString(),
                ringtoneTitle = Sounds.fileName(context, uri),
            )
        }
    }

    // Eine Auswahl ist nur gültig, wenn dazu auch ein Ton bzw. Sender gewählt ist.
    val canStart = when (sound.kind) {
        CountdownSoundKind.STANDARD -> true
        CountdownSoundKind.TONE -> sound.ringtoneUri != null
        CountdownSoundKind.RADIO -> sound.streamUrl != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Timer, contentDescription = null) },
        title = { Text("Countdown-Wecker") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Klingelt einmalig nach:")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PRESETS.forEach { m ->
                        FilterChip(
                            selected = custom.isEmpty() && selected == m,
                            onClick = { selected = m; custom = "" },
                            label = { Text(if (m < 60 || m % 60 != 0) "$m Min." else "${m / 60} Std.") },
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
                AssistChip(
                    enabled = canStart,
                    onClick = {
                        // Das Symbol nutzt beim Tippen den gemerkten Weckton – daher jetzt speichern
                        CountdownPrefs.save(context, minutes, sound)
                        if (!CountdownShortcuts.requestPin(context, minutes)) {
                            Toast.makeText(context, "Der Startbildschirm unterstützt das leider nicht", Toast.LENGTH_LONG).show()
                        }
                    },
                    label = { Text("${Countdowns.label(minutes)} als Symbol auf den Startbildschirm") },
                    leadingIcon = { Icon(Icons.Outlined.AddToHomeScreen, contentDescription = null) },
                )

                Text("Weckton", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val kinds = listOf(
                        CountdownSoundKind.STANDARD to "Standard",
                        CountdownSoundKind.TONE to "Eigener Ton",
                        CountdownSoundKind.RADIO to "Radio",
                    )
                    kinds.forEachIndexed { i, (k, label) ->
                        SegmentedButton(
                            selected = sound.kind == k,
                            onClick = {
                                sound = sound.copy(kind = k)
                                if (k == CountdownSoundKind.RADIO && sound.streamUrl == null) {
                                    stations.firstOrNull()?.let { sound = sound.copy(streamUrl = it.url, streamName = it.name) }
                                        ?: run { showStationDialog = true }
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = kinds.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }

                when (sound.kind) {
                    CountdownSoundKind.STANDARD -> Text(
                        "Klingelt mit dem Standard-Weckton.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    CountdownSoundKind.TONE -> {
                        Text(
                            sound.ringtoneTitle ?: if (sound.ringtoneUri == null) "Noch kein Ton gewählt" else "Eigener Ton",
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilledTonalButton(onClick = {
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Weckton wählen")
                                    .putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        sound.ringtoneUri?.let { Uri.parse(it) },
                                    )
                                runCatching { ringtonePicker.launch(intent) }
                            }) {
                                Icon(Icons.Outlined.MusicNote, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Klingelton")
                            }
                            FilledTonalButton(onClick = { runCatching { filePicker.launch(arrayOf("audio/*")) } }) {
                                Icon(Icons.Outlined.AudioFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("MP3 / Datei")
                            }
                        }
                    }

                    CountdownSoundKind.RADIO -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            stations.forEach { st ->
                                FilterChip(
                                    selected = sound.streamUrl == st.url,
                                    onClick = { sound = sound.copy(streamUrl = st.url, streamName = st.name) },
                                    label = { Text(st.name) },
                                )
                            }
                            AssistChip(
                                onClick = { showStationDialog = true },
                                label = { Text("Sender hinzufügen") },
                                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            )
                        }
                        Text(
                            "Startet das Radio nicht innerhalb von 25 Sekunden, klingelt der Standard-Weckton.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canStart,
                onClick = {
                    CountdownPrefs.save(context, minutes, sound)
                    onStart(minutes, sound)
                },
            ) { Text("Starten") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )

    if (showStationDialog) {
        StationDialog(
            onDismiss = {
                showStationDialog = false
                if (sound.kind == CountdownSoundKind.RADIO && sound.streamUrl == null) {
                    sound = sound.copy(kind = CountdownSoundKind.STANDARD)
                }
            },
            onSaved = { st ->
                showStationDialog = false
                sound = sound.copy(kind = CountdownSoundKind.RADIO, streamUrl = st.url, streamName = st.name)
            },
        )
    }
}
