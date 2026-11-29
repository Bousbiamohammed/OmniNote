package com.example.ui.components

import com.example.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Task counts of one note. [percent] is 0..100 and never divides by zero: a stats object only exists when total >= 1. */
data class TaskStats(val total: Int, val done: Int) {
    val percent: Int get() = if (total <= 0) 0 else done * 100 / total

    companion object {
        private val TASK = Regex("""^\s*[-*+]\s+\[([ xX])]\s+.*$""")

        /** Counts markdown checkbox lines (`- [ ]` / `- [x]`). Null when the note has no task lines at all. */
        fun of(markdown: String): TaskStats? {
            var total = 0
            var done = 0
            for (line in markdown.lines()) {
                val m = TASK.matchEntire(line) ?: continue
                total++
                if (m.groupValues[1].equals("x", ignoreCase = true)) done++
            }
            return if (total == 0) null else TaskStats(total, done)
        }
    }
}

/**
 * Small per-note progress panel, like the To Do screen's card: how many of this note's tasks are done
 * with a percentage and a bar. Rendered only when the note actually has task lines.
 */
@Composable
fun TaskProgressCard(stats: TaskStats, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("task_progress_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(tr("Task Progress"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    tr("${stats.done} of ${stats.total} completed"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("task_progress_count")
                )
            }
            Text(
                "${stats.percent}%",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("task_progress_percent")
            )
        }
        LinearProgressIndicator(
            progress = { stats.percent / 100f },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("task_progress_bar")
        )
        if (stats.done == stats.total) {
            Text(
                tr("Outstanding! All tasks completed!"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp).testTag("task_progress_done_note")
            )
        }
    }
}
