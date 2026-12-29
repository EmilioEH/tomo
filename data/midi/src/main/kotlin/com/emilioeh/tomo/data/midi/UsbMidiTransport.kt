package com.emilioeh.tomo.data.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.SystemClock
import com.emilioeh.tomo.midi.GatedMessage
import com.emilioeh.tomo.midi.Inbox
import com.emilioeh.tomo.midi.MidiParser
import com.emilioeh.tomo.midi.MidiSink
import com.emilioeh.tomo.midi.MidiTransport
import com.emilioeh.tomo.midi.SendTail
import com.emilioeh.tomo.midi.UsbMidiDevice
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * USB-C MIDI transport backed strictly by Android's `MidiManager` byte-stream API
 * (`TRANSPORT_MIDI_BYTE_STREAM`, `TYPE_USB`) on a single dedicated worker thread.
 */
class UsbMidiTransport(context: Context) : MidiTransport {
    private val appContext = context.applicationContext
    private val midiManager: MidiManager? = appContext.getSystemService(MidiManager::class.java)

    private val _connected = MutableStateFlow<UsbMidiDevice?>(null)
    override val connected: StateFlow<UsbMidiDevice?> = _connected

    @Volatile
    override var sink: MidiSink? = null

    @Volatile
    var portOpenMs: Long? = null
        private set

    private val inbox = Inbox(capacityMessages = 1024)
    private val commands = ConcurrentLinkedQueue<() -> Unit>()
    private val running = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

    @Volatile
    private var workerThread: Thread? = null

    @Volatile
    private var currentDeviceId: Int = -1

    @Volatile
    private var activeDevice: MidiDevice? = null

    @Volatile
    private var activeInputPort: MidiInputPort? = null

    @Volatile
    private var activeOutputPort: MidiOutputPort? = null

    @Volatile
    private var opening: Boolean = false

    private val sendLock = Any()
    private val tail = SendTail()

    private val parserSink = object : MidiSink {
        override fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) {
            sink?.onShort(status, data1, data2, nanos)
        }

        override fun onSysEx(bytes: ByteArray, nanos: Long) {
            sink?.onSysEx(bytes, nanos)
        }

        override fun onLost(nanos: Long) {
            sink?.onLost(nanos)
        }
    }

    private val parser = MidiParser(parserSink)

    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            val nanos = if (timestamp > 0L) timestamp else System.nanoTime()
            inbox.offer(msg, offset, count, nanos)
        }
    }

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            postWorker { maybeOpenDevice(device) }
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            postWorker {
                if (device.id == currentDeviceId) {
                    closeActiveDevice()
                }
            }
        }
    }

    fun start() {
        if (!started.compareAndSet(false, true)) return
        val manager = midiManager ?: return
        running.set(true)
        val thread = Thread(::workerLoop, "TomoMidiWorker").apply {
            isDaemon = true
            start()
        }
        workerThread = thread

        manager.registerDeviceCallback(
            MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
            { command -> postWorker { command.run() } },
            deviceCallback,
        )
        postWorker { scanExistingDevices() }
    }

    fun hasAttachedUsbMidiDevice(): Boolean {
        val manager = midiManager ?: return false
        return manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            .any { it.type == MidiDeviceInfo.TYPE_USB && it.inputPortCount > 0 && it.outputPortCount > 0 }
    }

    suspend fun startAndAwaitInitialConnection(timeoutMs: Long = 2000L) {
        start()
        if (connected.value != null) return
        if (!hasAttachedUsbMidiDevice()) return
        withTimeoutOrNull(timeoutMs) {
            connected.first { it != null }
        }
    }

    /** Lets everything that was sent reach the FM-1, then lets go of it. Blocks for up to half a second. */
    fun stop() {
        if (!started.compareAndSet(true, false)) return
        if (activeInputPort != null) tail.waitUntilOut()
        midiManager?.unregisterDeviceCallback(deviceCallback)
        running.set(false)
        inbox.wakeUp()
        val thread = workerThread
        workerThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            thread.join(1000)
        }
        closeActiveDevice()
    }

    override fun send(message: GatedMessage, atNanos: Long): Boolean {
        val bytes = message.copyBytes()
        return synchronized(sendLock) {
            val port = activeInputPort ?: return false
            try {
                port.send(bytes, 0, bytes.size, atNanos)
                tail.sent(atNanos)
                true
            } catch (_: IOException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
        }
    }

    private fun postWorker(task: () -> Unit) {
        commands.offer(task)
        inbox.wakeUp()
    }

    private fun workerLoop() {
        while (running.get()) {
            while (true) {
                val cmd = commands.poll() ?: break
                cmd()
            }
            inbox.drainTo(parser, parserSink)
            if (!running.get()) break
            val entry = inbox.pollWait(timeoutMs = 20) ?: continue
            when (entry) {
                is Inbox.Entry.Data -> parser.feed(entry.bytes, 0, entry.bytes.size, entry.nanos)
                is Inbox.Entry.Lost -> {
                    parser.reset()
                    parserSink.onLost(entry.nanos)
                }
            }
        }
    }

    private fun scanExistingDevices() {
        val manager = midiManager ?: return
        val usbDevices = manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            .filter { it.type == MidiDeviceInfo.TYPE_USB && it.inputPortCount > 0 && it.outputPortCount > 0 }
        usbDevices.firstOrNull()?.let { maybeOpenDevice(it) }
    }

    private fun maybeOpenDevice(info: MidiDeviceInfo) {
        if (!running.get() || activeDevice != null || opening) return
        if (info.type != MidiDeviceInfo.TYPE_USB || info.inputPortCount <= 0 || info.outputPortCount <= 0) return

        val manager = midiManager ?: return
        opening = true
        val openStartMs = SystemClock.elapsedRealtime()
        val productName = info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?.takeIf { it.isNotBlank() }
            ?: info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)?.takeIf { it.isNotBlank() }
            ?: "USB MIDI"

        manager.openDevice(
            info,
            { device ->
                postWorker {
                    opening = false
                    if (!running.get() || device == null) {
                        device?.close()
                        return@postWorker
                    }
                    val input = device.openInputPort(0)
                    val output = device.openOutputPort(0)
                    if (input == null || output == null) {
                        output?.close()
                        input?.close()
                        device.close()
                        return@postWorker
                    }
                    parser.reset()
                    inbox.clear()
                    synchronized(sendLock) {
                        activeDevice = device
                        activeInputPort = input
                        activeOutputPort = output
                        currentDeviceId = info.id
                    }
                    output.connect(receiver)
                    portOpenMs = (SystemClock.elapsedRealtime() - openStartMs).coerceAtLeast(0L)
                    _connected.value = UsbMidiDevice(productName = productName)
                }
            },
            null,
        )
    }

    private fun closeActiveDevice() {
        val input: MidiInputPort?
        val output: MidiOutputPort?
        val device: MidiDevice?
        synchronized(sendLock) {
            input = activeInputPort
            output = activeOutputPort
            device = activeDevice
            activeInputPort = null
            activeOutputPort = null
            activeDevice = null
            currentDeviceId = -1
        }
        opening = false
        portOpenMs = null
        tail.forget()
        runCatching { output?.disconnect(receiver) }
        runCatching { output?.close() }
        runCatching { input?.close() }
        runCatching { device?.close() }
        parser.reset()
        inbox.clear()
        val wasConnected = _connected.value != null
        _connected.value = null
        if (wasConnected) {
            parserSink.onLost(System.nanoTime())
        }
    }
}
