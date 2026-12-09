package de.miraculixx.mchallenge.modules.challenges

import de.miraculixx.challenge.api.settings.*

typealias Settings = Map<String, ChallengeSetting<*>>

/** All settings without their sections, a setting inside a section is named "section.key" */
fun Settings.flatten(parent: String = ""): Settings = buildMap {
    this@flatten.forEach { (key, setting) ->
        val path = if (parent.isEmpty()) key else "$parent.$key"
        if (setting is ChallengeSectionSetting<*>) putAll(setting.getValue().flatten(path))
        else put(path, setting)
    }
}

fun ChallengeSetting<*>.asText() = getValue().toString()

/** @return false if the text is not a valid value, the setting is not changed then */
fun ChallengeSetting<*>.setText(text: String): Boolean {
    when (this) {
        is ChallengeIntSetting -> setValue(text.toIntOrNull()?.takeIf { it in min..max } ?: return false)
        is ChallengeDoubleSetting -> setValue(text.toDoubleOrNull()?.takeIf { it in min..max } ?: return false)
        is ChallengeBoolSetting -> setValue(text.toBooleanStrictOrNull() ?: return false)
        is ChallengeEnumSetting -> setValue(text.takeIf { it in options } ?: return false)
        is ChallengeSectionSetting<*> -> return false
    }
    return true
}
