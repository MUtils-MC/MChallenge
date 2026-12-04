package de.miraculixx.mchallenge.fabric.client.display

import de.miraculixx.mchallenge.fabric.display.Cue

/** How a [Cue] looks and sounds */
class CueStyle(val color: Int, val markerIcon: String, val hurts: Boolean, val sound: HudSound) {
    companion object {
        fun of(cue: Cue) = when (cue) {
            Cue.HURT -> CueStyle(HudColors.RED, "icon/heart_broken", true, HudSound.HURT)
            Cue.LOSS -> CueStyle(HudColors.AMBER, "icon/block_crumble", false, HudSound.LOSS)
            Cue.GAIN -> CueStyle(HudColors.GREEN, "icon/check", false, HudSound.GAIN)
            Cue.NEWS -> CueStyle(HudColors.BLUE, "icon/news", false, HudSound.NEWS)
        }
    }
}
