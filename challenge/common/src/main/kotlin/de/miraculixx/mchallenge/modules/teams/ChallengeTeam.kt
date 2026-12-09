package de.miraculixx.mchallenge.modules.teams

import de.miraculixx.mcommons.serializer.UUIDSerializer
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.format.NamedTextColor
import java.util.*

@Serializable
data class ChallengeTeam(
    val name: String,
    var color: String,
    val members: MutableSet<@Serializable(UUIDSerializer::class) UUID> = mutableSetOf()
) {
    fun textColor() = NamedTextColor.NAMES.value(color) ?: NamedTextColor.WHITE
    fun tag() = "<$color>$name</$color>"
}
