package de.miraculixx.mchallenge.fabric.mods.force

import de.miraculixx.mchallenge.fabric.challenge.ChallengeContext
import de.miraculixx.mutils.fabric.event.EntityDeathEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.TamableAnimal

/** Die in every way once. The right death is canceled like with a totem, pets count for their owner */
class DeathHunt(ctx: ChallengeContext) : Hunt<String>(ctx, "death_hunt", "totem_of_undying") {
    override val all get() = KEYS

    init {
        ctx.listen<EntityDeathEvent> { event ->
            val entity = event.entity
            val player = entity as? ServerPlayer ?: ((entity as? TamableAnimal)?.owner as? ServerPlayer) ?: return@listen
            val message = entity.combatTracker.deathMessage
            if ((message.contents as? TranslatableContents)?.key != target) return@listen
            found(player.plainTextName)
            ctx.server.playerList.broadcastSystemMessage(message, false)
            if (entity is ServerPlayer) survive(entity, event)
        }
    }

    private fun survive(player: ServerPlayer, event: EntityDeathEvent) {
        event.cancelled = true
        player.health = 1f
        player.removeAllEffects()
        player.level().broadcastEntityEvent(player, 35)
        player.addEffect(MobEffectInstance(MobEffects.FIRE_RESISTANCE, 10 * 20, 1, false, false, false))
        player.addEffect(MobEffectInstance(MobEffects.RESISTANCE, 10 * 20, 2, false, false, false))
        player.addEffect(MobEffectInstance(MobEffects.REGENERATION, 3 * 20, 4, false, false, false))
        // Saved from the void
        if (player.y < player.level().minY) player.addEffect(MobEffectInstance(MobEffects.LEVITATION, 20 * 5, 19, false, false, false))
    }

    override fun id(entry: String) = entry
    override fun name(entry: String) = "<lang:$entry:'Player':'Something'>"

    private companion object {
        val EXCLUDED = setOf(
            "death.attack.sting.player", "death.attack.freeze.player", "death.attack.cramming.player", "death.attack.fireworks.player",
            "death.attack.anvil.player", "death.attack.magic.player", "death.attack.genericKill.player", "death.attack.generic.player",
            "death.attack.generic", "death.attack.thrown", "death.attack.thrown.player", "death.attack.sonic_boom.player",
            "death.attack.fallingBlock", "death.attack.fallingBlock.player", "death.attack.message_too_long",
            "death.attack.dragonBreath", "death.attack.dragonBreath.player", "death.attack.even_more_magic", "death.attack.genericKill"
        )
        val KEYS: List<String> by lazy {
            val text = DeathHunt::class.java.getResourceAsStream("/data/deathKeys.json")?.readBytes()?.decodeToString() ?: "{}"
            Json.parseToJsonElement(text).jsonObject.keys.filter { it.startsWith("death.") && !it.endsWith(".item") && it !in EXCLUDED }
        }
    }
}
