package com.emilioeh.tomo.data.audio

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import com.emilioeh.tomo.contracts.OutputRoute

/** [midi] are the names of the USB devices that take notes. No headset does, so one of those is a synth whatever Android calls it. */
internal fun routeOf(type: Int, name: String, midi: List<String> = emptyList()): OutputRoute = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
    -> OutputRoute.SPEAKER

    AudioDeviceInfo.TYPE_USB_DEVICE -> OutputRoute.FM1_RETURN
    AudioDeviceInfo.TYPE_USB_HEADSET -> if (isFm1Name(name) || midi.any { it.isBlank() || name.contains(it, ignoreCase = true) }) OutputRoute.FM1_RETURN else OutputRoute.OTHER

    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    -> OutputRoute.BLUETOOTH

    else -> OutputRoute.OTHER
}

/** Every USB name in the technical brief has one of these in it. */
internal fun isFm1Name(name: String) = name.contains("FM-1", ignoreCase = true) || name.contains("Felucca", ignoreCase = true)

/** Knows which sound devices are there, and says when that changes. */
internal class RouteWatcher(private val audio: AudioManager, private val usb: UsbManager?, handler: Handler, onChanged: () -> Unit) {
    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = onChanged()
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = onChanged()
            },
            handler,
        )
    }

    fun routeOf(device: AudioDeviceInfo): OutputRoute {
        val headset = device.type == AudioDeviceInfo.TYPE_USB_HEADSET
        return routeOf(device.type, device.productName.toString(), if (headset) midiNames() else emptyList())
    }

    /** Blank for one that does not say its name. */
    private fun midiNames(): List<String> = usb?.deviceList?.values.orEmpty()
        .filter { device -> (0 until device.interfaceCount).any { i -> device.getInterface(i).let { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == MIDI_STREAMING } } }
        .map { it.productName.orEmpty() }

    fun output(route: OutputRoute): AudioDeviceInfo? =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in CHOICES && routeOf(it) == route }

    fun outputs(): Set<OutputRoute> =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in CHOICES }.mapTo(mutableSetOf(OutputRoute.SPEAKER)) { routeOf(it) }

    /** The FM-1 by name, or else any USB sound that is not a headset: a firmware we have not met yet. */
    fun fm1Input(): AudioDeviceInfo? {
        val usb = audio.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { routeOf(it) == OutputRoute.FM1_RETURN }
        return usb.firstOrNull { isFm1Name(it.productName.toString()) } ?: usb.firstOrNull()
    }

    fun phoneMic(): AudioDeviceInfo? =
        audio.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }

    private companion object {
        /** From the USB audio class. */
        const val MIDI_STREAMING = 3

        /** Android also lists the earpiece, the phone line and the like. Nobody plays music through those. */
        val CHOICES = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        )
    }
}
