package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.defaultLocale
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mutils.fabric.event.DeathMessageEvent
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.LivingEntity
import java.util.*

/** Damage done by challenges. A death gets the message `event.death.<key>` in the default language, it is the same for everyone */
class ChallengeDamage internal constructor(private val session: ChallengeSession) {
    private val pending = HashMap<UUID, String>()

    internal fun setup() {
        session.scope.events.listen<DeathMessageEvent> { event ->
            val key = pending[event.entity.uuid] ?: return@listen
            event.message = defaultLocale.msg("event.death.$key", listOf(event.entity.name.string)).native()
        }
    }

    /** Ignores armor. [force] also ignores the short protection after a hit, so every single damage counts */
    fun hurt(entity: LivingEntity, amount: Float, death: String? = null, force: Boolean = false) = deal(entity, death, force) { it.damageSources().generic() to amount }

    /** Only players who play, creative and spectators are left alone */
    fun kill(entity: LivingEntity, death: String? = null) {
        if (entity is ServerPlayer && !entity.playing) return
        deal(entity, death, true) { it.damageSources().genericKill() to Float.MAX_VALUE }
    }

    private fun deal(entity: LivingEntity, death: String?, force: Boolean, source: (LivingEntity) -> Pair<DamageSource, Float>) {
        val level = entity.level() as? ServerLevel ?: return
        if (death != null) pending[entity.uuid] = death
        try {
            if (force) entity.damageCooldownTime = 0
            val (damage, amount) = source(entity)
            entity.hurtServer(level, damage, amount)
        } finally {
            pending.remove(entity.uuid)
        }
    }
}

/** Survival or adventure, so challenges should affect them */
val ServerPlayer.playing get() = !isSpectator && !isCreative
