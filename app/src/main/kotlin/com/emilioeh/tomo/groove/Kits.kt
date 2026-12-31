package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.HisKit
import com.emilioeh.tomo.audio.groove.KitPad
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnKind
import com.emilioeh.tomo.contracts.OwnPad
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.SampleDoc
import com.emilioeh.tomo.contracts.SampleMode
import com.emilioeh.tomo.fxsample.SoundModel

/** One drum of one of Tomo's kits: the hat of Jazz. */
data class DrumOf(val kit: PartSound, val from: DrumVoice) {
    val word: String get() = kit.pads[from.ordinal]
    val pad: KitPad get() = KitPad(kit, from)
}

/** What can lie where [drum] is: that drum of every kit, and then whatever is called the same and lies elsewhere. */
fun drumsFor(drum: DrumVoice): List<DrumOf> {
    val kits = PartSound.of(GroovePart.DRUMS)
    val here = kits.map { DrumOf(it, drum) }
    val words = here.map { it.word }.toSet()
    return here + kits.flatMap { kit -> DrumVoice.entries.filter { it != drum }.map { DrumOf(kit, it) } }.filter { it.word in words }
}

/** A kit of his that is still all of [base]. */
fun kitFrom(base: PartSound) = OwnSound(kind = OwnKind.KIT, like = GroovePart.DRUMS, sound = base.name)

private val OwnSound.base get() = PartSound.named(GroovePart.DRUMS, sound)
private fun drumKit(name: String?): PartSound? = PartSound.of(GroovePart.DRUMS).firstOrNull { it.name == name }

/** What [drum] plays. A pad that this Tomo cannot read is the drum of the kit it began from. */
fun OwnSound.padOf(drum: DrumVoice, sounds: (String) -> Sound?): KitPad {
    val pad = pads.firstOrNull { it.drum == drum }
    val edits = pad?.sample?.let { it.edits(sounds(it.pcm) ?: return@let null) }
    if (edits != null) return KitPad(edits, pad.level)
    val kit = drumKit(pad?.kit)
    return if (pad != null && pad.sample == null && kit != null) KitPad(kit, pad.from ?: drum, pad.level) else KitPad(base, drum)
}

fun OwnSound.toKit(sounds: (String) -> Sound?) = HisKit(DrumVoice.entries.map { padOf(it, sounds) })

/** With something else where [pad] lies. What is just as in its first kit is not written down. */
fun OwnSound.with(pad: OwnPad): OwnSound {
    val asBefore = pad.sample == null && pad.kit == sound && (pad.from ?: pad.drum) == pad.drum && pad.level == 1f
    return copy(pads = (pads.filter { it.drum != pad.drum } + listOfNotNull(pad.takeIf { !asBefore })).sortedBy { it.drum })
}

/** Its recordings under the names that [nameOf] gives them. The kit is what plays, so its sounds are there. A pad whose recording is lost stays without a word about it. */
fun OwnSound.renamed(kit: HisKit, nameOf: (Sound) -> String): OwnSound = copy(
    pads = pads.map { pad ->
        val sound = kit.pads[pad.drum.ordinal].sample?.sound
        if (pad.sample == null || sound == null) pad else pad.copy(sample = pad.sample!!.copy(pcm = nameOf(sound)))
    },
)

/** All packs it needs, so that they stay in memory. */
val HisKit.sounds: List<PartSound> get() = pads.filter { it.sample == null }.map { it.kit }.distinct()

/** A sound of his as [SampleDoc] says. */
fun SampleDoc.edits(pcm: Sound): SampleEdits {
    val end = endFrame.coerceIn(1, pcm.frames)
    return SampleEdits(pcm, startFrame.coerceIn(0, end - 1), end, mode, reversed, normalized, 0, pitchCents.coerceIn(-SoundModel.MOST_PITCH, SoundModel.MOST_PITCH), keepsLength)
}

/** How it is written down, once a pad has it. It plays once for every hit, however it is played on its own pad. */
fun SampleEdits.asPad(name: String, pcm: String) = SampleDoc(0, name, pcm, start, end, SampleMode.ONE_SHOT, reversed, normalized, pitchCents, keepsLength && pitchCents != 0)
