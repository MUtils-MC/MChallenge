package de.miraculixx.mchallenge.fabric.utils

import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.server.level.ServerPlayer

/** Operators and the host of a singleplayer world, even without cheats */
val CommandSourceStack.isAdmin get() = Commands.LEVEL_GAMEMASTERS.check(permissions()) || player?.let { server.isSingleplayerOwner(it.nameAndId()) } == true
val ServerPlayer.isAdmin get() = createCommandSourceStack().isAdmin
