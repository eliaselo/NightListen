package com.elajazz.nightlisten

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The part around A and B, stretched out, because one finger cannot hit a second in a sermon. */
@Composable
fun CloseUp(loop: Loop, shown: Shown, notes: SongNotes, remote: Remote) {
    val range by remember(loop, shown) {
        derivedStateOf { closeUp(loop, remote.position(shown), shown.duration) }
    }
    Column {
        Note("Close-up: ${clock(range.first)} to ${clock(range.last)}")
        SeekBar("Close-up position", { remote.position(shown) }, range, loop) { remote.seek(shown, it) }
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
            Nudge("A", Modifier.weight(1f)) { remote.nudgeA(shown, it) }
            if (loop.b != null) Nudge("B", Modifier.weight(1f)) { remote.nudgeB(shown, it) }
            else Spacer(Modifier.weight(1f))
        }
        if (loop.b == null) return@Column
        val saved = notes.parts.find { it.a == loop.a && it.b == loop.b }
        if (saved != null) {
            Row(
                Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Note("Saved as ${saved.name}.", Modifier.weight(1f), lines = 1)
                QuietButton("Delete") { remote.deletePart(shown.id, saved) }
            }
            return@Column
        }
        var name by rememberSaveable(shown.id, notes.parts.size) {
            mutableStateOf("Part ${notes.parts.size + 1}")
        }
        val focus = LocalFocusManager.current
        val save = {
            remote.savePart(shown, name.trim().ifEmpty { "Part" })
            focus.clearFocus()
        }
        Row(
            Modifier.padding(top = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically
        ) {
            Field(name, { name = it.take(24) }, "Name of this section", Modifier.weight(1f), onDone = save)
            QuietButton("Save", onClick = save)
        }
    }
}

internal fun closeUp(loop: Loop, position: Long, duration: Long): LongRange {
    if (loop.b == null) {
        val end = maxOf(loop.a + 25_000, position + 5_000)
        return (loop.a - 5_000).coerceAtLeast(0)..end.coerceAtMost(duration)
    }
    val margin = maxOf(3_000, (loop.b - loop.a) / 4)
    return (loop.a - margin).coerceAtLeast(0)..(loop.b + margin).coerceAtMost(duration)
}

@Composable
private fun Nudge(name: String, modifier: Modifier, onNudge: (Long) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.background(Night.Tile, shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NudgeButton("−1 s", "$name 1 second earlier") { onNudge(-1000) }
        Text(
            name, Modifier.weight(1f),
            color = Night.Muted,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        NudgeButton("+1 s", "$name 1 second later") { onNudge(1000) }
    }
}

@Composable
private fun NudgeButton(text: String, label: String, onClick: () -> Unit) = BoxButton(
    text, Modifier.width(54.dp),
    fill = Night.Tile,
    label = label,
    onClick = onClick
)
