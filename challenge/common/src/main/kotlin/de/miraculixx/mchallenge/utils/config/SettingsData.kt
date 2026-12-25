package de.miraculixx.mchallenge.utils.config

import de.miraculixx.mcommons.serializer.LocaleSerializer
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class SettingsData(
    var debug: Boolean = false,
    var language: @Serializable(with = LocaleSerializer::class) Locale = Locale.ENGLISH,
    val gui: GuiSettings = GuiSettings(),
    var reset: Boolean = false,
    var resetSeed: String? = null,
    var metrics: Boolean = true,
    /** Fabric only, lets players without the mod watch instead of kicking them */
    var vanillaSpectators: Boolean = false
)

@Serializable
data class GuiSettings(
    var compact: Boolean = false,
    var itemTheme: String = "default",
    var textTheme: String = "default"
)