package com.emilioeh.tomo.ui

import com.emilioeh.tomo.groove.LONGEST_NAME
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.groove.color
import com.emilioeh.tomo.groove.partName
import com.emilioeh.tomo.tape.JamKeeper
import com.emilioeh.tomo.tape.JamsUi
import com.emilioeh.tomo.tape.Performance
import com.emilioeh.tomo.tape.Performances
import com.emilioeh.tomo.tape.PerformancesUi
import com.emilioeh.tomo.tape.TapePage
import com.emilioeh.tomo.ui.parts.ButtonRow
import com.emilioeh.tomo.ui.parts.Choice
import com.emilioeh.tomo.ui.parts.Choices
import com.emilioeh.tomo.ui.parts.HoldButton
import com.emilioeh.tomo.ui.parts.Pressable
import com.emilioeh.tomo.ui.parts.SoftButton
import com.emilioeh.tomo.ui.theme.Glyph
import com.emilioeh.tomo.ui.theme.GlyphIcon
import com.emilioeh.tomo.ui.theme.Line
import com.emilioeh.tomo.ui.theme.LocalSizes
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.words
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import com.emilioeh.tomo.THIS_SONG
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.SongAbout
import com.emilioeh.tomo.contracts.SoundFile
import com.emilioeh.tomo.groove.shown
import com.emilioeh.tomo.groove.word
import kotlin.math.roundToInt

/**
 * Something he can type over. It is kept when he is done with it: with the key for that, when he goes to something else, or when
 * he leaves the page.
 */
@Composable
fun WordField(value: String, onKeep: (String) -> Unit, spoken: String, modifier: Modifier = Modifier, hint: String = "", most: Int = JamKeeper.MOST_NAME, big: Boolean = false, many: Boolean = false) {
    var typed by remember(value) { mutableStateOf(value) }
    val keep by rememberUpdatedState({ if (typed != value) onKeep(typed) })
    val focus = LocalFocusManager.current
    var here by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { keep() } }
    BasicTextField(
        value = typed,
        onValueChange = { typed = it.take(most) },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).background(Tomo.Control, RoundedCornerShape(20.dp))
            .onFocusChanged { if (here && !it.isFocused) keep(); here = it.isFocused }.semantics { contentDescription = spoken },
        textStyle = words(LocalSizes.current.words(if (big) 20.sp else 16.sp), if (big) 800 else 600),
        singleLine = !many,
        minLines = if (many) 3 else 1,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (many) ImeAction.Default else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        cursorBrush = SolidColor(Tomo.Gold),
        decorationBox = { words ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Alignment.CenterStart) {
                if (typed.isEmpty() && hint.isNotEmpty()) Line(hint, 16.sp, 500, color = Tomo.QuietText)
                words()
            }
        },
    )
}

/** A short name to type over: the old one is picked already, and the keyboard is up. */
@Composable
fun RenameField(name: String, onName: (String) -> Unit, spoken: String, onDone: () -> Unit, /** The keyboard comes by itself. */ focused: Boolean = true) {
    var field by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focused) focus.requestFocus() }
    BasicTextField(
        value = field,
        onValueChange = {
            // A little more than fits, so that nothing he is still changing gets lost.
            if (it.text.length <= 2 * LONGEST_NAME) { field = it; onName(it.text) }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).background(Tomo.Control, RoundedCornerShape(24.dp)).focusRequester(focus).semantics { contentDescription = spoken },
        textStyle = words(LocalSizes.current.words(19.sp), 700),
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        cursorBrush = SolidColor(Tomo.Gold),
        decorationBox = { words -> Box(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) { words() } },
    )
}

/** What a song page needs from everywhere. */
private class Songs(val page: TapePage, val jams: JamsUi, val live: PerformancesUi, val somethingToSave: Boolean, val onSend: (ExportedWav) -> Unit) {
    val model get() = page.model
    val keeper get() = page.model.jams
    val performances get() = page.model.performances
    val ui get() = page.ui

    /** Where one of the list is, unless it is the one he is in. */
    fun other(id: String?): SessionSummary? = jams.saved.firstOrNull { it.id == id && it.id != jams.open?.id }

    fun look() = CoverLook(keeper.aboutNow())
}

/** The row beside Tomo: all songs or all recordings, and a new one. Folded, a song that he looks at has its way back there. */
@Composable
fun SongsHead(page: TapePage, jams: JamsUi, wide: Boolean, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    val model = page.model
    val shown = page.ui.song
    if (shown != null && !wide) {
        Pressable({ model.showSong(null) }, spoken = "Back to all songs") { GlyphIcon(Glyph.BACK, 18.dp, Tomo.Text, Tomo.Night) }
        val other = jams.saved.firstOrNull { it.id == shown && it.id != jams.open?.id }
        Column(Modifier.weight(1f)) {
            Line(other?.name ?: jams.open?.name ?: "This song", 19.sp, 800, Modifier.semantics { heading() }, Tomo.Gold)
            Line(if (other != null) dayOf(other.savedAtEpochMs) else stateOf(jams), 13.sp, 500, color = Tomo.QuietText)
        }
    } else {
        Choices(listOf(Choice("Songs", spoken = "All songs"), Choice("Recordings", spoken = "All recordings")), if (page.ui.recordings) 1 else 0, { model.showRecordings(it == 1) }, if (wide) Modifier.width(260.dp) else Modifier.weight(1f))
        SoftButton("New", model::startSong, if (wide) Modifier.width(110.dp) else Modifier.width(84.dp), glyph = Glyph.PLUS, glyphSize = 14.dp, textSize = 16.sp, spoken = "New song with empty tracks")
    }
}

private fun stateOf(jams: JamsUi) = when {
    jams.open == null -> "Not saved yet"
    jams.changed -> "Changed since you saved it"
    else -> "Saved"
}

/** His catalog: all songs, and each with its cover, its words and its recordings. */
@Composable
fun SongsScreen(page: TapePage, jams: JamsUi, somethingToSave: Boolean, onSend: (ExportedWav) -> Unit, layout: Layout, modifier: Modifier = Modifier) {
    val performances = page.model.performances
    DisposableEffect(performances) { onDispose { performances.stopHearing(); performances.settle() } }
    val live by performances.state.collectAsState()
    val songs = Songs(page, jams, live, somethingToSave, onSend)
    val shown = page.ui.song
    // The keyboard covers what stands under the page, too, so only the rest of it takes room away here.
    val keyboard = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    val room = modifier.fillMaxSize().padding(bottom = (keyboard - 130.dp).coerceAtLeast(0.dp))
    if (layout == Layout.COVER) {
        if (shown == null) SongList(songs, wide = false, room) else key(shown) { Details(songs, room) }
    } else Row(room, Arrangement.spacedBy(if (layout == Layout.UNFOLDED) 28.dp else 14.dp)) {
        SongList(songs, wide = true, Modifier.weight(1f).fillMaxHeight())
        key(shown ?: THIS_SONG) { Details(songs, Modifier.weight(1.1f).fillMaxHeight()) }
    }
}

@Composable
private fun Title(text: String) = Line(text, 17.sp, 800, Modifier.padding(top = 4.dp).semantics { heading() }, Tomo.QuietText)

// ---- the list

@Composable
private fun SongList(songs: Songs, wide: Boolean, modifier: Modifier) {
    val list = rememberLazyListState()
    var opened by remember { mutableStateOf<String?>(null) }
    LazyColumn(modifier.padding(horizontal = 4.dp), list, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val told = songs.live.message ?: songs.jams.message
        if (!wide && told != null) item("told") { Notice(told, Modifier.fillMaxWidth()) }
        if (songs.ui.recordings) {
            if (songs.live.kept.isEmpty()) item("none") { Notice("Nothing recorded yet. Record a song live, or let Tomo make a mix of it, and it's kept here.", Modifier.fillMaxWidth()) }
            items(songs.live.kept, { it.id }) { RecordingRow(it, songs, opened == it.id, { opened = if (opened == it.id) null else it.id }, named = true) }
            return@LazyColumn
        }
        item("now") { NowRow(songs, wide) }
        val others = songs.jams.saved.filter { it.id != songs.jams.open?.id }
        if (songs.jams.saved.isEmpty() || others.isNotEmpty()) item("title") { if (others.isEmpty()) Notice("Save keeps your song here in Tomo, so you can open it again and change it. To get it out of Tomo, tap the song and make a recording that you can share.", Modifier.fillMaxWidth().padding(top = 6.dp)) else Title("Your songs") }
        items(others, { it.id }) { SongRow(it, songs, wide) }
    }
}

/** The one he is in stands first, with the button that keeps it. */
@Composable
private fun NowRow(songs: Songs, wide: Boolean) {
    val picked = wide && songs.other(songs.ui.song) == null
    val jams = songs.jams
    val name = songs.keeper.suggestedName()
    ListRow(songs.look(), name, stateOf(jams), picked, "This song: $name", { songs.model.showSong(THIS_SONG) }, Tomo.Gold) {
        if (songs.somethingToSave && (jams.open == null || jams.changed)) SoftButton(if (jams.busy == "Saving") "Saving" else "Save", { if (jams.busy == null) songs.keeper.save(name) }, Modifier.width(76.dp), fill = Tomo.Gold, textSize = 16.sp, spoken = "Save this song")
    }
}

@Composable
private fun SongRow(song: SessionSummary, songs: Songs, wide: Boolean) {
    val about = listOf(lengthOf(song.seconds), song.key?.shown?.name, dayOf(song.savedAtEpochMs)).filterNotNull().joinToString(", ")
    ListRow(CoverLook(song), song.name, about, wide && songs.ui.song == song.id, "Look at ${song.name}", { songs.model.showSong(song.id) }) {
        Pressable({ if (songs.jams.busy == null) songs.model.hearSong(song.id) }, spoken = "Play ${song.name}") { GlyphIcon(Glyph.PLAY, 22.dp, Tomo.Gold, Tomo.Night) }
    }
}

@Composable
private fun ListRow(look: CoverLook, name: String, under: String, picked: Boolean, spoken: String, onClick: () -> Unit, color: Color = Tomo.Text, end: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().then(if (picked) Modifier.background(Tomo.Control, RoundedCornerShape(18.dp)) else Modifier).padding(end = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Pressable(onClick, Modifier.weight(1f).semantics { selected = picked }, spoken = spoken) {
            Row(Modifier.fillMaxWidth().padding(4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                SongCover(look, 52.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Line(name, 17.sp, 700, color = color)
                    Line(under, 14.sp, 500, color = Tomo.QuietText)
                }
            }
        }
        end()
    }

// ---- one song

@Composable
private fun Details(songs: Songs, modifier: Modifier) = Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp), Arrangement.spacedBy(8.dp)) {
    val told = songs.live.message ?: songs.jams.message
    if (told != null) Notice(told, Modifier.fillMaxWidth())
    val other = songs.other(songs.ui.song)
    if (other == null) ThisSong(songs) else OtherSong(other, songs)
}

/** The one he is in: keep it, make something of it to send, and write down what it is. */
@Composable
private fun ThisSong(songs: Songs) {
    val jams = songs.jams
    val keeper = songs.keeper
    val open = jams.open
    val id = open?.id ?: keeper.aboutNow().songId.orEmpty()
    val name = remember(open, jams.draft) { keeper.suggestedName() }
    if (!songs.somethingToSave && open == null) {
        Notice("Play something or record a sound, and it becomes a song that you can save here.", Modifier.fillMaxWidth())
        return
    }
    Words(songs.look(), name, jams.about, songs) { called, about -> keeper.describe(open?.id, called, about) }
    ButtonRow(Modifier.fillMaxWidth()) {
        val done = open != null && !jams.changed
        SoftButton(if (jams.busy == "Saving") "Saving" else if (done) "Saved in Tomo" else "Save in Tomo", { if (jams.busy == null) keeper.save(keeper.suggestedName()) }, Modifier.weight(1f), fill = if (done) Tomo.Control else Tomo.Gold, glyph = Glyph.CHECK.takeIf { done }, spoken = "Save song in Tomo")
        if (open != null) SoftButton("Save a copy", { if (jams.busy == null) keeper.save(open.name, asNew = true) }, Modifier.weight(1f))
    }
    Facts(keeper.aboutNow().run { listOfNotNull(key?.shown?.name, "tempo ${bpm.roundToInt()}", lengthOf(maxOf(keeper.secondsOf(1), keeper.secondsOfSong()))) }, songs.look().tracks)
    Recordings(id, songs)
    MakeMix(songs)
    Note(jams.about.note) { keeper.describe(open?.id, name, jams.about.copy(note = it)) }
    if (open != null) DeleteSong(open.id, songs)
}

@Composable
private fun OtherSong(song: SessionSummary, songs: Songs) {
    val about = SongAbout(song.artist, song.note)
    val keep = { name: String, new: SongAbout -> songs.keeper.describe(song.id, name, new) }
    Words(CoverLook(song), song.name, about, songs, keep)
    ButtonRow(Modifier.fillMaxWidth()) {
        SoftButton(if (songs.jams.busy == "Opening") "Opening" else "Keep jamming", { if (songs.jams.busy == null) songs.model.jamOn(song.id) }, Modifier.weight(1.4f), fill = Tomo.Gold, spoken = "Open ${song.name} and keep jamming")
        SoftButton("Play", { if (songs.jams.busy == null) songs.model.hearSong(song.id) }, Modifier.weight(1f), glyph = Glyph.PLAY, spoken = "Play ${song.name}")
    }
    Facts(listOfNotNull(song.key?.shown?.name, "tempo ${song.bpm.roundToInt()}", lengthOf(song.seconds)), song.tracks)
    Recordings(song.id, songs)
    Note(song.note) { keep(song.name, about.copy(note = it)) }
    DeleteSong(song.id, songs)
}

/** Its cover, and beside that its name and who it is by. */
@Composable
private fun Words(look: CoverLook, name: String, about: SongAbout, songs: Songs, onKeep: (String, SongAbout) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    SongCover(look, 106.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
        WordField(name, { onKeep(it, about) }, "Name of this song", big = true)
        ArtistField(about.artist, songs, "Artist of this song") { onKeep(name, about.copy(artist = it)) }
    }
}

/** Who it is by. Left alone, it is what he calls himself. */
@Composable
private fun ArtistField(own: String?, songs: Songs, spoken: String, onKeep: (String?) -> Unit) {
    val usual = songs.ui.artist
    // The first name that he types is his own, and from then on every song has it.
    WordField(own ?: usual, { typed ->
        val name = typed.trim()
        if (usual.isEmpty() && name.isNotEmpty()) { songs.model.setArtist(name); onKeep(null) } else onKeep(name.takeIf { it.isNotEmpty() && it != usual })
    }, spoken, hint = "Your artist name, for all songs")
    if (own != null && own != usual) SoftButton("Use $own for all songs", { songs.model.setArtist(own); onKeep(null) }, Modifier.fillMaxWidth(), textSize = 15.sp)
}

@Composable
private fun Facts(facts: List<String>, tracks: List<GroovePart>) {
    val what = tracks.distinct().map { kind -> tracks.count { it == kind }.let { if (it == 1) kind.word else "$it ${kind.word}" } }
    Quiet(facts.joinToString(", ").replaceFirstChar(Char::uppercase) + "." + if (what.isEmpty()) "" else " " + what.joinToString(", ") + ".", Modifier.fillMaxWidth())
}

@Composable
private fun Note(note: String?, onKeep: (String) -> Unit) {
    Title("Note")
    WordField(note.orEmpty(), onKeep, "Note about this song", hint = "Only for you. It stays in Tomo.", most = JamKeeper.MOST_NOTE, many = true)
}

/** It asks what happens to the recordings, and leaves them alone unless he says otherwise. */
@Composable
private fun DeleteSong(id: String, songs: Songs) {
    val count = songs.live.kept.count { it.about.songId == id }
    var too by remember { mutableStateOf(false) }
    Spacer(Modifier.height(6.dp))
    if (count > 0) Choices(listOf(Choice(if (count == 1) "Keep its recording" else "Keep its $count recordings"), Choice(if (count == 1) "Delete it, too" else "Delete them, too")), if (too) 1 else 0, { too = it == 1 }, Modifier.fillMaxWidth())
    HoldButton("Hold to delete this song", { songs.model.deleteSong(id, recordings = too) }, Modifier.fillMaxWidth())
}

// ---- what he made of it

@Composable
private fun Recordings(songId: String, songs: Songs) {
    val live = songs.live
    val made = live.kept.filter { it.about.songId == songId }
    if (made.isEmpty()) return
    var opened by remember(live.fresh) { mutableStateOf(live.fresh) }
    Title("Recordings")
    for (one in made) key(one.id) { RecordingRow(one, songs, opened == one.id, { opened = if (opened == one.id) null else one.id }, named = one.about.name != null) }
}

/** One he has made: hear it, and with a tap on it send it, name it or let it go. */
@Composable
private fun RecordingRow(it: Performance, songs: Songs, opened: Boolean, onOpen: () -> Unit, named: Boolean) {
    val performances = songs.performances
    val live = songs.live
    val name = performances.nameOf(it)
    val playing = live.playing == it.id
    val kind = if (it.about.live) "Live" else "Mix"
    val day = performances.dayOf(it)
    val back = if (opened) Modifier.background(Tomo.Bar, RoundedCornerShape(22.dp)).padding(8.dp) else Modifier
    Column(Modifier.fillMaxWidth().then(back), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Pressable({ performances.hear(it.id) }, spoken = if (playing) "Stop $name" else "Hear $name, $kind from $day") { GlyphIcon(if (playing) Glyph.STOP else Glyph.PLAY, 22.dp, Tomo.Gold, Tomo.Night) }
            Pressable(onOpen, Modifier.weight(1f), spoken = "$name, $kind from $day", state = if (opened) "Open" else null) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Line(if (named) name else "$kind, ${lengthOf(it.seconds)}", 17.sp, 700)
                        Line(if (named) "$kind, ${lengthOf(it.seconds)}, $day" else day, 14.sp, 500, color = Tomo.QuietText)
                    }
                    GlyphIcon(if (opened) Glyph.CLOSE else Glyph.MORE, 16.dp, Tomo.QuietText, Tomo.Night)
                }
            }
        }
        if (!opened) return@Column
        val small = megabytes(it.seconds * 33_000L)
        val whole = megabytes(it.bytes)
        Choices(
            listOf(Choice("Small, $small MB", spoken = "A small file, M4A, $small megabytes"), Choice("Full, $whole MB", spoken = "All of the sound, WAV, $whole megabytes")),
            if (live.file == SoundFile.M4A) 0 else 1, { at -> performances.sendAs(if (at == 0) SoundFile.M4A else SoundFile.WAV) }, Modifier.fillMaxWidth(),
        )
        SoftButton(if (live.sending == it.id) "One moment" else "Share", { performances.send(it, songs.onSend) }, Modifier.fillMaxWidth(), fill = Tomo.Gold, glyph = Glyph.SHARE, textSize = 19.sp, spoken = "Share $name")
        val artist = performances.artistOf(it)
        // Many apps look for no name inside a WAV.
        val shown = if (live.file == SoundFile.M4A) "Other apps will show \"$name\"" + (if (artist.isEmpty()) "" else " by $artist") + ", with its cover." else "The file is called \"$name\". Many apps show only that, and no artist or cover."
        Quiet("$shown It also goes to your phone's Music, in the folder Tomo.", Modifier.fillMaxWidth())
        WordField(name, { typed -> performances.describe(it.id) { old -> old.copy(name = typed.trim().ifEmpty { null }) } }, "Name of this recording")
        ArtistField(it.about.artist, songs, "Artist of this recording") { typed -> performances.describe(it.id) { old -> old.copy(artist = typed) } }
        WordField(it.about.note.orEmpty(), { typed -> performances.describe(it.id) { old -> old.copy(note = typed.trim().ifEmpty { null }) } }, "Note about this recording", hint = "A note, only for you", most = JamKeeper.MOST_NOTE)
        HoldButton("Hold to delete this recording", { performances.delete(it.id) }, Modifier.fillMaxWidth())
    }
}

private val ROUNDS = listOf(1, 2, 4, 8)

/** One recording with everything he hears: the song or this loop a few times, or what he does live. */
@Composable
private fun MakeMix(songs: Songs) {
    val page = songs.page
    val jams = songs.keeper
    val song = page.groove.song.size
    var rounds by remember { mutableStateOf(2) }
    var wholeSong by remember(song > 0) { mutableStateOf(song > 0) }
    val mixing = songs.jams.mixing
    if (!songs.performances.possible) return
    Title("Get it out of Tomo")
    Quiet("Make an audio recording of your song. Then you can share it with other apps.", Modifier.fillMaxWidth())
    when {
        !page.hasMusic -> return Notice("Put something in a track first. Then you can make a recording of your song, to hear and to send.", Modifier.fillMaxWidth())
        mixing != null -> {
            Notice(songs.jams.mixingNote ?: "Making your mix")
            Box(Modifier.fillMaxWidth().height(16.dp).background(Tomo.Control, RoundedCornerShape(8.dp))) {
                Box(Modifier.fillMaxWidth(mixing.coerceIn(.04f, 1f)).height(16.dp).background(Tomo.Gold, RoundedCornerShape(8.dp)))
            }
            return SoftButton("Stop", jams::cancelMix, Modifier.fillMaxWidth())
        }
        else -> {
            SoftButton("Record it live", page.model::perform, Modifier.fillMaxWidth(), fill = Tomo.Record)
            Quiet("You play, mute and move sliders, and Tomo records all you hear.", Modifier.fillMaxWidth())
            if (song > 0) Choices(listOf(Choice("All in order", spoken = "Mix all parts in order"), Choice("Just ${partName(page.groove.letter)}")), if (wholeSong) 0 else 1, { wholeSong = it == 0 }, Modifier.fillMaxWidth())
            if (!wholeSong) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Line("Play the loop", 15.sp, 700)
                Choices(ROUNDS.map { Choice("${it}x", spoken = if (it == 1) "Once" else "$it times") }, ROUNDS.indexOf(rounds), { rounds = ROUNDS[it] }, Modifier.weight(1f), textSize = 17.sp)
            }
            val long = if (wholeSong) jams.secondsOfSong() else jams.secondsOf(rounds)
            if (long > JamKeeper.LONGEST_MIX_SECONDS) Notice("A mix can be 15 minutes at most, and this is longer.", Modifier.fillMaxWidth())
            else SoftButton("Let Tomo mix it, ${lengthOf(long)}", { jams.mix(rounds, wholeSong) }, Modifier.fillMaxWidth(), spoken = "Make the mix")
        }
    }
}

private fun megabytes(bytes: Long) = if (bytes < 9_950_000) "%.1f".format(Locale.US, maxOf(bytes / 1e6, .1)) else "${bytes / 1_000_000}"
private fun lengthOf(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)
private fun dayOf(ms: Long) = DateTimeFormatter.ofPattern("MMM d", Locale.US).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))
