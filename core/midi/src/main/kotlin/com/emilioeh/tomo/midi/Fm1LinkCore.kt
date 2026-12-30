package com.emilioeh.tomo.midi

import com.emilioeh.tomo.contracts.BeatClock
import com.emilioeh.tomo.contracts.ChipSource
import com.emilioeh.tomo.contracts.FirmwareId
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.Fm1KeyListener
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.Fm1Readout
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.TomoSettings
import com.emilioeh.tomo.profiles.GestureMidi
import com.emilioeh.tomo.profiles.KEY_LIGHTS
import com.emilioeh.tomo.profiles.Match
import com.emilioeh.tomo.profiles.MidiWrites
import com.emilioeh.tomo.profiles.Profiles
import com.emilioeh.tomo.profiles.findFirmware
import com.emilioeh.tomo.profiles.gestureMidiFor
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.round
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pure-Kotlin core of [Fm1Link] testable on the JVM against any scripted [MidiTransport].
 */
class Fm1LinkCore(
    private val transport: MidiTransport,
    private val settings: SettingsStore,
    private val startTransport: () -> Unit = {},
    private val stopTransport: () -> Unit = {},
    private val scheduleAfter: (delayMs: Long, action: () -> Unit) -> Unit,
    private val gate: OutboundGate = OutboundGate(),
    private val clock: () -> Long = System::nanoTime,
    private val shortTimeoutMs: Long = 1000L,
    private val fullTimeoutMs: Long = 500L,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clockPollIntervalMs: Long = 10L,
    private val onIncomingClockMessage: ((status: Int, data1: Int, data2: Int, nanos: Long) -> Unit)? = null,
) : Fm1Link {

    private class Session(
        val generation: Long,
        val usbName: String,
        val profile: FirmwareProfile,
        val version: String?,
        val reportedChip: Int?,
        val gestureMidi: GestureMidi,
        val words: MidiWords,
        val knobs: KnobThinner,
        val board: ReadoutBoard,
    ) {
        fun isKeyLight(channel: Int, note: Int) = profile.hasKeyLights && channel == 1 && note < KEY_LIGHTS
    }

    private val stateLock = Any()
    private val echoFilter = EchoFilter()
    private val heldNotes = HeldNotes()
    private val screenReader = ScreenReader()
    private val clockFollower = ClockFollower { _externalClock.value = it }
    private val clockSender = ClockSender(gate) { msg, atNanos -> transport.send(msg, atNanos) }

    private val _state = MutableStateFlow<LinkState>(LinkState.Unplugged)
    override val state: StateFlow<LinkState> = _state

    private val _readout = MutableStateFlow(Fm1Readout())
    override val readout: StateFlow<Fm1Readout> = _readout

    private val _externalClock = MutableStateFlow<BeatClock?>(null)
    override val externalClock: StateFlow<BeatClock?> = _externalClock

    private val keyEvents = KeyEvents()
    override var keyListener: Fm1KeyListener?
        get() = keyEvents.listener
        set(value) {
            keyEvents.listener = value
        }

    private val partKeyEvents = PartKeyEvents()
    override var partKeyListener: Fm1KeyListener?
        get() = partKeyEvents.listener
        set(value) {
            partKeyEvents.listener = value
        }

    private var lastPartNoteNanos: Long = 0L

    @Volatile
    var drivenClock: BeatClock? = null
        private set

    @Volatile
    private var latestSettings: TomoSettings = TomoSettings()

    private val pendingShort = AtomicReference<CompletableDeferred<IdentityAnswer.Name>?>(null)
    private val pendingFull = AtomicReference<CompletableDeferred<IdentityAnswer.Name>?>(null)

    private var started = false
    private var generationCounter = 0L
    private var activeSession: Session? = null

    /** Note-offs for notes that were on when the cable came out. The FM-1 has a battery and may still ring. */
    private var leftRinging: Pair<FirmwareId, ByteArray>? = null
    private var pendingAskUsbName: String? = null
    private var pendingAskVersion: String? = null
    private var pendingAskChip: Int? = null
    private var settingsJob: Job? = null
    private var usbJob: Job? = null
    private var probeJob: Job? = null
    private var clockJob: Job? = null
    private var helloJob: Job? = null
    private var tickWatchJob: Job? = null

    private val midiSink = object : MidiSink {
        override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
            if (status == 0xF8 || status == 0xFA || status == 0xFB || status == 0xFC || status == 0xF2) {
                val forward = synchronized(stateLock) {
                    val follows = activeSession != null && !clockSender.isLeading
                    if (follows) {
                        clockFollower.onMessage(status, data1, data2, nanos)
                        if (clockFollower.isRunning) watchTicksLocked()
                        activeSession?.let { session ->
                            val words = session.words.of(status, data1, data2)
                            if (words != null) updateReadoutLocked(session) { it.copy(lastIn = words) }
                        }
                    }
                    follows
                }
                if (forward) {
                    onIncomingClockMessage?.invoke(status, data1, data2, nanos)
                }
                return
            }
            if (status !in 0x80..0xEF) return
            val accepted = synchronized(stateLock) {
                val session = activeSession ?: return@synchronized false
                val isNews = echoFilter.shouldAcceptIncoming(status, data1, data2, nanos)
                if (isNews) {
                    val words = session.words.of(status, data1, data2)
                    updateReadoutLocked(session) { if (words == null) it else it.copy(lastIn = words) }
                }
                isNews
            }
            if (!accepted) return

            val type = status and 0xF0
            val channel = (status and 0x0F) + 1
            if (type == 0x90 && data2 > 0) {
                keyEvents.onNote(channel, data1, data2, nanos)
                partKeyEvents.onNote(channel, data1, data2, nanos)
            } else if (type == 0x80 || (type == 0x90 && data2 == 0)) {
                keyEvents.onNote(channel, data1, 0, nanos)
                partKeyEvents.onNote(channel, data1, 0, nanos)
            }
        }

        override fun onSysEx(bytes: ByteArray, nanos: Long) {
            val aboutScreen = synchronized(stateLock) {
                val session = activeSession?.takeIf { it.profile.hasScreenReader }
                if (session != null && screenReader.hear(bytes, clock())) {
                    updateReadoutLocked(session)
                    // Take a warning down again when its time is up.
                    laterInSession(session.generation, ScreenReader.KEEP_NANOS / 1_000_000L) { updateReadoutLocked(session) }
                    true
                } else {
                    false
                }
            }
            if (aboutScreen) return
            val answer = parseIdentityReply(bytes) as? IdentityAnswer.Name ?: return
            val waitingFull = pendingFull.get()
            if (waitingFull != null && !waitingFull.isCompleted) {
                waitingFull.complete(answer)
                return
            }
            val waitingShort = pendingShort.get()
            if (waitingShort != null && !waitingShort.isCompleted) {
                waitingShort.complete(answer)
            }
        }

        override fun onLost(nanos: Long) {
            val shouldRelease = synchronized(stateLock) {
                echoFilter.reset()
                activeSession?.let { updateReadoutLocked(it) }
                activeSession != null
            }
            if (shouldRelease) {
                keyEvents.releaseAll()
                partKeyEvents.releaseAll()
            }
        }
    }

    override fun start() {
        synchronized(stateLock) {
            if (started) return
            started = true
            transport.sink = midiSink
        }
        startTransport()
        settingsJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settings.settings.collect {
                latestSettings = it
                synchronized(stateLock) { pickSampleKeysChannelLocked() }
            }
        }
        usbJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            transport.connected.collect { device ->
                if (device == null) {
                    disconnectLocked()
                } else {
                    beginConnecting(device.productName)
                }
            }
        }
    }

    /** FoMni-1's strings always come on Channel 1; its other channels are the chord and the bass. */
    private fun pickSampleKeysChannelLocked() {
        val isFomni = activeSession?.profile?.id == FirmwareId.FOMNI
        keyEvents.channel = if (isFomni) 1 else latestSettings.sampleKeysChannel.coerceIn(1, 16)
    }

    override fun stop() {
        val jobs: List<Job?>
        val shouldNotify: Boolean
        synchronized(stateLock) {
            if (!started) return
            started = false
            jobs = listOf(probeJob, usbJob, settingsJob, clockJob)
            probeJob = null
            usbJob = null
            settingsJob = null
            clockJob = null
            activeSession?.let { releaseHeldNotesIfAnyLocked(it) }
            stopListeningToScreenLocked(sayBye = true)
            clockSender.stopOnDevice()
            pendingShort.getAndSet(null)?.cancel()
            pendingFull.getAndSet(null)?.cancel()
            shouldNotify = releaseSessionLocked(notifyListener = false)
        }
        jobs.forEach { it?.cancel() }
        if (shouldNotify) {
            keyEvents.releaseAll()
            partKeyEvents.releaseAll()
        }
        transport.sink = null
        stopTransport()
    }

    override fun chooseFirmware(id: FirmwareId) {
        val usbName: String
        val version: String?
        val chip: Int?
        synchronized(stateLock) {
            val current = _state.value
            usbName = when (current) {
                is LinkState.AskWhichFirmware -> current.usbName
                is LinkState.Ready -> activeSession?.usbName ?: return
                else -> return
            }
            version = pendingAskVersion ?: activeSession?.version
            chip = pendingAskChip ?: activeSession?.reportedChip
            activeSession?.let { releaseHeldNotesIfAnyLocked(it) }
            activateSessionLocked(usbName, id, version, chip)
            latestSettings = latestSettings.copy(
                firmwareByUsbName = latestSettings.firmwareByUsbName + (usbName to id.name),
            )
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settings.update { old ->
                old.copy(firmwareByUsbName = old.firmwareByUsbName + (usbName to id.name))
            }
        }
    }

    override fun perform(gesture: PlayGesture): Boolean {
        synchronized(stateLock) {
            val session = activeSession ?: return false
            if (gesture === PlayGesture.LetGoOfEverything) {
                val includeCc123 = session.profile.id != FirmwareId.FOMNI
                val releaseBytes = heldNotes.releaseAllBytes(
                    includeAllNotesOffCc = includeCc123,
                    keep = { channel, note -> session.isKeyLight(channel, note) },
                )
                // Reset GestureMidi's internal chord memory without double-sending note-offs.
                session.gestureMidi.write(PlayGesture.PlayChord(null), NOOP_WRITES)
                val now = clock()
                if (releaseBytes.isNotEmpty()) {
                    sendGatedLocked(releaseBytes, now)
                }
                scheduleSafetyPartReleaseIfQueuedLocked(
                    session = session,
                    baseReleaseBytes = releaseBytes,
                    channels = session.profile.partChannels.values.toSet(),
                    includeCc123 = includeCc123,
                    now = now,
                )
                return true
            }

            val isKnob = gesture is PlayGesture.Knob
            val writes = object : MidiWrites {
                override fun now(bytes: ByteArray) {
                    if (isKnob) session.knobs.move(bytes, clock()) else sendGatedLocked(bytes, clock())
                }

                override fun after(ms: Long, bytes: ByteArray) {
                    val copy = bytes.copyOf()
                    laterInSession(session.generation, ms) { sendGatedLocked(copy, clock()) }
                }
            }
            return session.gestureMidi.write(gesture, writes)
        }
    }

    override fun playPartNote(part: GroovePart, note: Int, velocity: Int, atNanos: Long): Boolean {
        synchronized(stateLock) {
            val session = activeSession ?: return false
            val channel = session.profile.partChannels[part] ?: return false
            if (channel !in 1..16 || note !in 0..127) return false
            val status = if (velocity > 0) 0x90 + (channel - 1) else 0x80 + (channel - 1)
            val vel = if (velocity > 0) velocity.coerceIn(1, 127) else 0
            val bytes = byteArrayOf(status.toByte(), note.toByte(), vel.toByte())
            val gated = gate.admit(bytes) ?: return false
            val now = clock()
            val sendAt = if (atNanos > 0L) atNanos else 0L
            val echoStamp = if (sendAt > now) sendAt else now
            heldNotes.recordBytes(bytes)
            echoFilter.recordOutgoing(bytes, echoStamp)
            val sent = transport.send(gated, sendAt)
            if (sent && velocity > 0 && sendAt > lastPartNoteNanos) {
                lastPartNoteNanos = sendAt
            }
            val words = session.words.of(bytes)
            updateReadoutLocked(session) { if (words == null) it else it.copy(lastOut = words) }
            return sent
        }
    }

    override fun setPartVolume(part: GroovePart, volume: Float): Boolean {
        synchronized(stateLock) {
            val session = activeSession ?: return false
            val channel = session.profile.partChannels[part] ?: return false
            if (channel !in 1..16 || volume.isNaN()) return false
            val value = round(volume.coerceIn(0f, 1f) * 127f).toInt().coerceIn(0, 127)
            val bytes = byteArrayOf((0xB0 + (channel - 1)).toByte(), 7, value.toByte())
            session.knobs.move(bytes, clock())
            return true
        }
    }

    override fun silenceParts() {
        synchronized(stateLock) {
            val session = activeSession ?: return
            val channels = session.profile.partChannels.values.toSet()
            if (channels.isEmpty()) return
            val includeCc123 = session.profile.id != FirmwareId.FOMNI
            val releaseBytes = heldNotes.releaseChannelsBytes(channels, includeAllNotesOffCc = includeCc123)
            val now = clock()
            if (releaseBytes.isNotEmpty()) {
                sendGatedLocked(releaseBytes, now)
            }
            scheduleSafetyPartReleaseIfQueuedLocked(
                session = session,
                baseReleaseBytes = releaseBytes,
                channels = channels,
                includeCc123 = includeCc123,
                now = now,
            )
        }
    }

    /** Runs [action] under the lock, unless the cable came out or the firmware changed meanwhile. */
    private fun laterInSession(generation: Long, delayMs: Long, action: () -> Unit) {
        scheduleAfter(delayMs) {
            synchronized(stateLock) {
                if (activeSession?.generation == generation) action()
            }
        }
    }

    override fun driveClock(clock: BeatClock?) {
        synchronized(stateLock) {
            drivenClock = clock
            if (clock != null) clockFollower.reset()
            clockSender.setClock(clock, this.clock())
            syncClockPumpLocked()
        }
    }

    /** Notices when the FM-1's ticks stop coming without a word. */
    private fun watchTicksLocked() {
        if (tickWatchJob?.isActive == true) return
        tickWatchJob = scope.launch {
            while (isActive) {
                delay(TICK_WATCH_MS)
                synchronized(stateLock) {
                    clockFollower.checkStillTicking(this@Fm1LinkCore.clock())
                    if (!clockFollower.isRunning) {
                        tickWatchJob = null
                        return@launch
                    }
                }
            }
        }
    }

    private fun syncClockPumpLocked() {
        if (started && activeSession != null && clockSender.isRunning) {
            if (clockJob?.isActive != true) {
                clockJob = scope.launch {
                    while (isActive) {
                        delay(clockPollIntervalMs)
                        synchronized(stateLock) {
                            if (!started || activeSession == null || !clockSender.isRunning) return@launch
                            clockSender.advance(this@Fm1LinkCore.clock())
                        }
                    }
                }
            }
        } else {
            clockJob?.cancel()
            clockJob = null
        }
    }

    private fun beginConnecting(usbName: String) {
        val oldProbe: Job?
        val gen: Long
        val shouldNotify: Boolean
        synchronized(stateLock) {
            oldProbe = probeJob
            shouldNotify = if (_state.value != LinkState.Unplugged) {
                releaseSessionLocked(notifyListener = false)
            } else {
                false
            }
            gen = ++generationCounter
            pendingAskUsbName = usbName
            pendingAskVersion = null
            pendingAskChip = null
            _state.value = LinkState.Connecting(usbName)
        }
        oldProbe?.cancel()
        if (shouldNotify) {
            keyEvents.releaseAll()
            partKeyEvents.releaseAll()
        }

        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val shortDeferred = CompletableDeferred<IdentityAnswer.Name>()
            pendingShort.set(shortDeferred)
            pendingFull.set(null)

            val shortQuery = gate.admit(IdentityProtocol.shortQuery())
            if (shortQuery == null || !transport.send(shortQuery)) {
                synchronized(stateLock) {
                    if (generationCounter == gen && started) {
                        _state.value = LinkState.Failed("Could not talk to the FM-1 over USB.")
                    }
                }
                return@launch
            }

            val shortAnswer = withTimeoutOrNull(shortTimeoutMs) { shortDeferred.await() }
            pendingShort.set(null)
            if (shortAnswer == null) {
                synchronized(stateLock) {
                    if (generationCounter == gen && started) {
                        _state.value = LinkState.Failed("The FM-1 did not answer the identity check.")
                    }
                }
                return@launch
            }

            var fullText: String? = null
            var reportedChip = shortAnswer.chip
            if (IdentityProtocol.shouldQueryFull(shortAnswer.text)) {
                val fullDeferred = CompletableDeferred<IdentityAnswer.Name>()
                pendingFull.set(fullDeferred)
                val fullQuery = gate.admit(IdentityProtocol.fullQuery())
                if (fullQuery != null && transport.send(fullQuery)) {
                    val fullAnswer = withTimeoutOrNull(fullTimeoutMs) { fullDeferred.await() }
                    if (fullAnswer != null) {
                        fullText = fullAnswer.text
                        if (fullAnswer.chip != null) reportedChip = fullAnswer.chip
                    }
                }
                pendingFull.set(null)
            }

            synchronized(stateLock) {
                if (generationCounter != gen || !started) return@synchronized
                val remembered = latestSettings.firmwareByUsbName[usbName]
                    ?.let { savedName -> FirmwareId.entries.firstOrNull { it.name == savedName } }
                when (val match = findFirmware(usbName, shortAnswer.text, fullText, remembered)) {
                    is Match.Found -> activateSessionLocked(usbName, match.id, match.version, reportedChip)
                    is Match.Ask -> {
                        pendingAskUsbName = usbName
                        pendingAskVersion = null
                        pendingAskChip = reportedChip
                        _state.value = LinkState.AskWhichFirmware(usbName, match.choices)
                    }
                }
            }
        }
        synchronized(stateLock) {
            if (generationCounter == gen) probeJob = job
        }
    }

    private fun activateSessionLocked(
        usbName: String,
        firmwareId: FirmwareId,
        version: String?,
        reportedChip: Int?,
    ) {
        val wasAlreadyReady = activeSession != null
        stopListeningToScreenLocked(sayBye = wasAlreadyReady)
        val profile = Profiles.of(firmwareId)
        val gen = ++generationCounter
        heldNotes.clear()
        lastPartNoteNanos = 0L
        echoFilter.reset()
        echoFilter.fomniMode = firmwareId == FirmwareId.FOMNI
        gate.screenReaderAllowed = profile.hasScreenReader
        activeSession = Session(
            generation = gen,
            usbName = usbName,
            profile = profile,
            version = version,
            reportedChip = reportedChip,
            gestureMidi = gestureMidiFor(firmwareId),
            words = MidiWords(firmwareId),
            knobs = KnobThinner(
                send = { sendGatedLocked(it, clock()) },
                callMeIn = { delayMs, action -> laterInSession(gen, delayMs, action) },
            ),
            board = ReadoutBoard(
                publish = { _readout.value = it },
                callMeIn = { delayMs, action -> laterInSession(gen, delayMs, action) },
            ),
        )
        _readout.value = Fm1Readout()
        pickSampleKeysChannelLocked()
        partKeyEvents.channels = profile.partChannels.values.toSet()
        pendingAskUsbName = null
        pendingAskVersion = null
        pendingAskChip = null

        val (chipName, chipSource) = resolveChipBadge(reportedChip, latestSettings.flashChip)
        _state.value = LinkState.Ready(
            profile = profile,
            version = version,
            chip = chipName,
            chipSource = chipSource,
        )
        if (!wasAlreadyReady) {
            clockSender.onConnected(clock())
        }
        syncClockPumpLocked()
        if (profile.hasScreenReader) startListeningToScreenLocked(gen)
        leftRinging?.let { (id, noteOffs) -> if (id == firmwareId) sendGatedLocked(noteOffs, clock()) }
        leftRinging = null
        if (profile.hasKeyLights) {
            // Lights left on when the cable came out last time. An "off" makes no sound.
            val allOff = ByteArray(KEY_LIGHTS * 3)
            for (key in 0 until KEY_LIGHTS) {
                allOff[key * 3] = 0x90.toByte()
                allOff[key * 3 + 1] = key.toByte()
            }
            sendGatedLocked(allOff, clock())
        }
    }

    private fun startListeningToScreenLocked(generation: Long) {
        sendQuestionLocked(OutboundGate.screenReaderHello())
        sendQuestionLocked(OutboundGate.screenReaderWhere())
        helloJob = scope.launch {
            while (isActive) {
                delay(ScreenReader.HELLO_EVERY_MS)
                synchronized(stateLock) {
                    if (activeSession?.generation != generation) return@launch
                    sendQuestionLocked(OutboundGate.screenReaderHello())
                }
            }
        }
    }

    private fun stopListeningToScreenLocked(sayBye: Boolean) {
        val wasListening = helloJob != null
        helloJob?.cancel()
        helloJob = null
        screenReader.reset()
        if (wasListening && sayBye) sendQuestionLocked(OutboundGate.screenReaderBye())
    }

    private fun sendQuestionLocked(bytes: ByteArray) {
        gate.admit(bytes)?.let { transport.send(it, 0L) }
    }

    private fun updateReadoutLocked(session: Session, edit: (Fm1Readout) -> Fm1Readout = { it }) {
        val now = clock()
        val text = screenReader.textAt(now)
        val chord = chordLocked(session)
        session.board.change(now) { edit(it).copy(text = text, chord = chord) }
    }

    /** The chord from keys held on the FM-1 and in Tomo together. */
    private fun chordLocked(session: Session): String? {
        val notes = HashSet<Int>()
        val add = { channel: Int, note: Int ->
            if (session.words.hasPitch(channel, note)) notes += note
        }
        echoFilter.forEachSounding(add)
        heldNotes.forEach(add)
        return ChordNamer.name(notes)
    }

    private fun resolveChipBadge(reportedChip: Int?, savedChip: String): Pair<String, ChipSource> =
        when (reportedChip) {
            IdentityProtocol.CHIP_UC25HQ80 -> "UC25HQ80" to ChipSource.REPORTED
            IdentityProtocol.CHIP_P25Q80 -> "P25Q80" to ChipSource.REPORTED
            else -> savedChip to ChipSource.SET_BY_YOU
        }

    private fun sendGatedLocked(bytes: ByteArray, nanos: Long): Boolean {
        val gated = gate.admit(bytes) ?: return false
        heldNotes.recordBytes(bytes)
        echoFilter.recordOutgoing(bytes, nanos)
        val sent = transport.send(gated, 0L)
        activeSession?.let { session ->
            val words = session.words.of(bytes)
            updateReadoutLocked(session) { if (words == null) it else it.copy(lastOut = words) }
        }
        return sent
    }

    private fun disconnectLocked() {
        val shouldNotify: Boolean
        synchronized(stateLock) {
            pendingShort.getAndSet(null)?.cancel()
            pendingFull.getAndSet(null)?.cancel()
            probeJob?.cancel()
            probeJob = null
            activeSession?.takeIf { heldNotes.count() > 0 }?.let { session ->
                val id = session.profile.id
                leftRinging = id to heldNotes.releaseAllBytes(includeAllNotesOffCc = id != FirmwareId.FOMNI)
            }
            shouldNotify = releaseSessionLocked(notifyListener = false)
        }
        if (shouldNotify) {
            keyEvents.releaseAll()
            partKeyEvents.releaseAll()
        }
    }

    private fun releaseHeldNotesIfAnyLocked(session: Session) {
        val now = clock()
        val includeCc123 = session.profile.id != FirmwareId.FOMNI
        val releaseBytes = if (heldNotes.count() > 0) {
            heldNotes.releaseAllBytes(includeAllNotesOffCc = includeCc123)
        } else {
            ByteArray(0)
        }
        session.gestureMidi.write(PlayGesture.PlayChord(null), NOOP_WRITES)
        if (releaseBytes.isNotEmpty()) {
            sendGatedLocked(releaseBytes, now)
        }
        scheduleSafetyPartReleaseIfQueuedLocked(
            session = session,
            baseReleaseBytes = releaseBytes,
            channels = session.profile.partChannels.values.toSet(),
            includeCc123 = includeCc123,
            now = now,
        )
    }

    private fun scheduleSafetyPartReleaseIfQueuedLocked(
        session: Session,
        baseReleaseBytes: ByteArray,
        channels: Set<Int>,
        includeCc123: Boolean,
        now: Long,
    ) {
        val pendingUntil = lastPartNoteNanos
        lastPartNoteNanos = 0L
        if (pendingUntil <= now || channels.isEmpty()) return
        val out = ArrayList<Byte>(baseReleaseBytes.size + channels.size * 3)
        forEachChannelMessage(baseReleaseBytes) { status, d1, d2 ->
            if ((status and 0xF0) == 0x80 && ((status and 0x0F) + 1) in channels) {
                out.add(status.toByte())
                out.add(d1.toByte())
                out.add(d2.toByte())
            }
        }
        if (includeCc123) {
            for (ch in channels.filter { it in 1..16 }.sorted()) {
                out.add((0xB0 + (ch - 1)).toByte())
                out.add(123)
                out.add(0)
            }
        }
        if (out.isEmpty()) return
        val futureBytes = out.toByteArray()
        val gated = gate.admit(futureBytes) ?: return
        val sendAt = pendingUntil + SAFETY_RELEASE_DELAY_NANOS
        echoFilter.recordOutgoing(futureBytes, sendAt)
        transport.send(gated, sendAt)
    }

    private fun releaseSessionLocked(notifyListener: Boolean): Boolean {
        val wasActive = _state.value != LinkState.Unplugged
        activeSession = null
        stopListeningToScreenLocked(sayBye = false)
        pendingAskUsbName = null
        pendingAskVersion = null
        pendingAskChip = null
        ++generationCounter
        clockJob?.cancel()
        clockJob = null
        clockSender.onDisconnected()
        heldNotes.clear()
        lastPartNoteNanos = 0L
        partKeyEvents.clearChannelsSilently()
        echoFilter.reset()
        echoFilter.fomniMode = false
        gate.screenReaderAllowed = false
        _state.value = LinkState.Unplugged
        _readout.value = Fm1Readout()
        clockFollower.reset()
        tickWatchJob?.cancel()
        tickWatchJob = null
        if (notifyListener && wasActive) {
            keyEvents.releaseAll()
            partKeyEvents.releaseAll()
        }
        return wasActive
    }

    private companion object {
        const val TICK_WATCH_MS = 250L
        const val SAFETY_RELEASE_DELAY_NANOS = 1_000_000L

        val NOOP_WRITES = object : MidiWrites {
            override fun now(bytes: ByteArray) = Unit
            override fun after(ms: Long, bytes: ByteArray) = Unit
        }
    }
}
