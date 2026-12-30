package com.emilioeh.tomo.tape

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.emilioeh.tomo.audio.tape.RecordSource
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices

/** Nothing to do there right now. It can still be read. */
internal fun Modifier.dim(on: Boolean): Modifier = if (on) alpha(.45f) else this

private val SOURCES = listOf(RecordSource.FM1_AND_SAMPLER to "Both", RecordSource.SAMPLER_ONLY to "Phone", RecordSource.FM1_ONLY to "FM-1")

/** Which sounds end up in a recording. */
@Composable
fun SourceRow(source: RecordSource, onSource: (RecordSource) -> Unit) =
    Choices(SOURCES.map { Choice(it.second) }, SOURCES.indexOfFirst { it.first == source }, { onSource(SOURCES[it].first) }, Modifier.fillMaxWidth())
