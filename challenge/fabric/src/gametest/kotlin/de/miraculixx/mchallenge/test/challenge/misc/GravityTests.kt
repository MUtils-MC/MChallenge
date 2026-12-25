@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.misc

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.fabric.display.Cue
import de.miraculixx.mchallenge.fabric.mods.misc.Gravity
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** The gravity switches after the delay, players and mobs get it, the client too. After the duration it is normal again */
object GravityTests : ChallengeTestGroup(Challenges.GRAVITY) {
    private const val NORMAL = 0.08
    private const val ITEM = 0.04

    private fun close(a: Double, b: Double) = kotlin.math.abs(a - b) < 1e-6

    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 136)
        val cow = test.server.computeOnServer<java.util.UUID, Exception> { s -> EntityTypes.COW.spawn(s.overworld(), arena.at(3, 0, 3), EntitySpawnReason.COMMAND)!!.uuid }
        test.start(Challenges.GRAVITY, "delay" to 3, "duration" to 4)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "GRAVITY.gravity" } }, 40)
        test.waitForCue("GRAVITY.gravity", Cue.NEWS, 100)
        test.context.waitTicks(25)
        val (player, mob) = test.server.computeOnServer<Pair<Double, Double>, Exception> { s ->
            s.playerList.players.first().getAttributeValue(Attributes.GRAVITY) to (s.overworld().getEntity(cow) as net.minecraft.world.entity.LivingEntity).getAttributeValue(Attributes.GRAVITY)
        }
        val state = Gravity.State.entries.firstOrNull { close(NORMAL * it.gravity, player) && it != Gravity.State.NORMAL }
        check(state != null, "gravity $player is no custom state")
        val expected = NORMAL * state!!.gravity
        check(close(mob, expected), "gravity of the cow in $state: $mob, expected $expected")
        val client = test.context.computeOnClient<Double, Exception> { it.player!!.getAttributeValue(Attributes.GRAVITY) }
        check(close(client, expected), "gravity on the client in $state: $client, expected $expected")
        val item = test.server.computeOnServer<Pair<Int, Double>, Exception> { s ->
            val entity = ItemEntity(s.overworld(), arena.center.x + 2.5, arena.center.y + 3.0, arena.center.z + 2.5, ItemStack(Items.STICK))
            s.overworld().addFreshEntity(entity)
            entity.id to entity.gravity
        }
        check(close(item.second, ITEM * state.gravity), "gravity of an item in $state: ${item.second}")
        test.context.waitTicks(5)
        val clientItem = test.context.computeOnClient<Double?, Exception> { it.level!!.getEntity(item.first)?.gravity }
        check(clientItem != null && close(clientItem, ITEM * state.gravity), "gravity of the item on the client in $state: $clientItem")
        test.context.takeScreenshot("gravity-${state.key}")
        test.server.waitFor({ s -> close(NORMAL, s.playerList.players.first().getAttributeValue(Attributes.GRAVITY)) }, 120)
        test.stop()
        test.server.runCommand("kill @e[type=cow]")
        test.server.runCommand("kill @e[type=item]")
        arena.heal()
    }
}
