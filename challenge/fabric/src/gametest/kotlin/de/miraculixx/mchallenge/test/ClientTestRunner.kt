@file:Suppress("UnstableApiUsage")

package de.miraculixx.mchallenge.test

import de.miraculixx.mchallenge.fabric.challenge.ChallengeSession
import de.miraculixx.mchallenge.fabric.challenge.FabricChallenges
import de.miraculixx.mchallenge.fabric.login.ServerLogin
import de.miraculixx.mchallenge.test.core.CoreClientTests
import de.miraculixx.mchallenge.test.core.WorldResetTests
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.sounds.SoundSource
import java.util.*

/** The core client tests, then all selected challenge groups in one world */
class ClientTestRunner : FabricClientGameTest {
    private val messages: MutableList<String> = Collections.synchronizedList(ArrayList())

    override fun runTest(context: ClientGameTestContext) {
        TestSelection.validate()
        context.runOnClient<Exception> { it.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0) }
        ClientReceiveMessageEvents.GAME.register { message, _ -> messages += message.string }
        if (TestSelection.core) {
            CoreClientTests(messages).run(context)
            WorldResetTests().run(context)
        }

        val groups = ChallengeTestGroups.selected
        if (groups.isEmpty()) return
        // The login has its own tests in the core
        ServerLogin.devPremium = true
        try {
            context.worldBuilder().create().use { world ->
                world.server.waitFor { ChallengeSession.of(it)?.login?.premium == true }
                world.server.runOnServer<Exception> { s -> FabricChallenges.available.forEach { ChallengeSession.of(s)!!.data(it).active = false } }
                groups.forEach { group ->
                    messages.clear()
                    group.client(ChallengeTestContext(context, world.server, messages))
                }
            }
        } finally {
            ServerLogin.devPremium = false
        }
    }
}
