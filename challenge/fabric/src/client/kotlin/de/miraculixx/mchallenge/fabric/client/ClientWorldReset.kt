package de.miraculixx.mchallenge.fabric.client

import com.mojang.serialization.Lifecycle
import de.miraculixx.mchallenge.fabric.utility.WorldReset
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.client.gui.screens.GenericMessageScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.server.IntegratedServer
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentUtils
import net.minecraft.server.MinecraftServer.MultiplayerScope
import net.minecraft.server.RegistryLayer
import net.minecraft.world.flag.FeatureFlags
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.level.levelgen.WorldGenSettings
import net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings
import net.minecraft.world.level.storage.LevelResource
import net.minecraft.world.level.storage.PrimaryLevelData
import org.slf4j.LoggerFactory
import java.util.*

/** Creates the singleplayer world again like "Re-Create" in the world list, in the same folder and without a screen in between */
object ClientWorldReset {
    private class Lan(val scope: MultiplayerScope, val commands: Boolean, val port: Int)

    private val logger = LoggerFactory.getLogger("MChallenge")
    private var lan: Lan? = null

    fun register() {
        WorldReset.singleplayer = { server, seed ->
            val levelId = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().fileName.toString()
            val lan = (server as? IntegratedServer)?.takeIf { it.isPublished }?.let { Lan(it.multiplayerScope, it.guestCommandAccess, it.port) }
            Minecraft.getInstance().execute { reset(Minecraft.getInstance(), levelId, seed, lan) }
        }
        // Guests can join again on the same port
        ClientPlayConnectionEvents.JOIN.register { _, _, client ->
            val lan = lan ?: return@register
            this.lan = null
            val server = client.singleplayerServer ?: return@register
            client.gui.hud.chat.addClientSystemMessage(when {
                !server.publishServer(lan.scope, lan.commands, lan.port) -> Component.translatable("commands.publish.failed")
                lan.scope == MultiplayerScope.LAN -> Component.translatable("menu.multiplayerOptions.publish.started.lan", ComponentUtils.copyOnClickText(lan.port.toString()))
                else -> Component.translatable("menu.multiplayerOptions.publish.started.online")
            })
        }
    }

    private fun reset(mc: Minecraft, levelId: String, seed: Long?, lan: Lan?) {
        mc.disconnect(GenericMessageScreen(tr("fabric.reset.progress")), false)
        try {
            val flows = mc.createWorldOpenFlows()
            val old = mc.levelSource.validateAndCreateAccess(levelId).use { flows.recreateWorldData(it) }
            val settings = old.first
            val context = old.second.apply { validate() }
            WorldReset.deleteLevel(mc.levelSource.getLevelPath(levelId))

            // Same as CreateWorldScreen.onCreate
            val dimensions = context.selectedDimensions()
            val baked = dimensions.bake(context.datapackDimensions())
            val layers = context.worldgenRegistries().replaceFrom(RegistryLayer.DIMENSIONS, baked.dimensionsRegistryAccess())
            val features = context.dataConfiguration().enabledFeatures()
            val lifecycle = layers.compositeAccess().allRegistriesLifecycle().add(if (FeatureFlags.isExperimental(features)) Lifecycle.experimental() else Lifecycle.stable())
            val rules = GameRules(features).apply { setAll(context.initialWorldCreationOptions().gameRuleOverwrites(), null) }
            val options = context.options().withSeed(seed?.let { OptionalLong.of(it) } ?: OptionalLong.empty())
            val data = WorldDataAndGenSettings(PrimaryLevelData(settings, baked.specialWorldProperty(), lifecycle), WorldGenSettings(options, dimensions))

            this.lan = lan
            flows.createLevelFromExistingSettings(mc.levelSource.createAccess(levelId), context.dataPackResources(), layers, data, Optional.of(rules))
        } catch (e: Exception) {
            logger.error("Could not reset the world $levelId", e)
            this.lan = null
            mc.gui.setScreen(TitleScreen())
            SystemToast.onWorldAccessFailure(mc, levelId)
        }
    }
}
