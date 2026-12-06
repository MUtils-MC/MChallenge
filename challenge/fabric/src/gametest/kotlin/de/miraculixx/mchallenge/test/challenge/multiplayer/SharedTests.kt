@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test.challenge.multiplayer

import de.miraculixx.mchallenge.fabric.client.display.ClientDisplays
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mchallenge.test.ChallengeTestContext
import de.miraculixx.mchallenge.test.ChallengeTestGroup
import de.miraculixx.mchallenge.test.challenge.Arena
import de.miraculixx.mchallenge.test.check
import de.miraculixx.mchallenge.test.checkEquals
import de.miraculixx.mchallenge.test.fakePlayer
import de.miraculixx.mutils.fabric.client.render.EntityMarks
import de.miraculixx.mchallenge.fabric.client.ClientChallenges
import de.miraculixx.mchallenge.fabric.client.mods.multiplayer.LimitedSkillsClient
import de.miraculixx.mchallenge.fabric.client.mods.multiplayer.RoleScreen
import de.miraculixx.mchallenge.fabric.mods.multiplayer.LimitedSkills
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3

/** Players share their state or split skills, with a second player on the server */
object SharedTests : ChallengeTestGroup(Challenges.MIRROR, Challenges.LIMITED_SKILLS) {
    override fun client(test: ChallengeTestContext) {
        val arena = Arena(test, 84)
        val other = test.server.computeOnServer<ServerPlayer, Exception> { fakePlayer(it.overworld(), Vec3.atBottomCenterOf(arena.at(3, 0, 0)), "Other") }
        try {
            mirror(test, arena, other)
        } finally {
            test.server.runOnServer<Exception> { it.playerList.remove(other) }
        }
        limitedSkills(test, arena)
    }

    private fun mirror(test: ChallengeTestContext, arena: Arena, other: ServerPlayer) {
        test.start(Challenges.MIRROR, "hearts" to true)
        test.context.waitTicks(5)
        test.player { it.hurtServer(it.level(), it.damageSources().generic(), 4f) }
        test.server.waitFor({ other.health < 17f }, 20)
        test.waitForMessage("received")
        test.context.takeScreenshot("mirror")
        test.stop()
        arena.heal()
        other.health = 20f
    }

    private fun pigHidden(test: ChallengeTestContext, pig: LivingEntity) =
        test.context.computeOnClient<Boolean, Exception> { client -> client.level!!.getEntity(pig.id)?.let { EntityMarks.isHidden(it) } == true }

    private fun hit(test: ChallengeTestContext, pig: LivingEntity) = test.player { player ->
        pig.invulnerableTime = 0
        val before = pig.health
        pig.hurtServer(player.level(), player.damageSources().playerAttack(player), 2f)
        before - pig.health
    }

    /** Needs the mod, so only the own player plays: alone the random role is always damage */
    private fun limitedSkills(test: ChallengeTestContext, arena: Arena) {
        val pig = test.server.computeOnServer<LivingEntity, Exception> {
            EntityTypes.PIG.spawn(it.overworld(), arena.at(0, 0, 3), EntitySpawnReason.COMMAND)!!.apply { isNoAi = true }
        }
        test.start(Challenges.LIMITED_SKILLS, "random" to true)
        test.context.waitFor({ ClientDisplays.shown.any { it.id == "LIMITED_SKILLS.role" } }, 40)
        checkEquals(2f, hit(test, pig), "damage of the damage role")
        test.context.waitFor({ pigHidden(test, pig) }, 20)
        test.context.takeScreenshot("limited-skills")
        test.stop()
        check(!pigHidden(test, pig), "pig stays hidden")

        test.start(Challenges.LIMITED_SKILLS, "random" to false)
        test.context.waitFor({ it.gui.screen() is RoleScreen }, 40)
        test.context.takeScreenshot("limited-skills-roles")
        test.context.runOnClient<Exception> { (ClientChallenges.running.values.single() as LimitedSkillsClient).choose(LimitedSkills.Role.SEE) }
        test.context.waitFor({ it.gui.screen() == null }, 40)
        checkEquals(0f, hit(test, pig), "damage of the see role")
        check(!pigHidden(test, pig), "pig hidden for the see role")
        test.stop()
        test.server.runOnServer<Exception> { pig.discard() }
        arena.heal()
    }
}
