package de.miraculixx.mchallenge.fabric.utils

import de.miraculixx.mutils.fabric.AdminCheck
import net.minecraft.commands.CommandSourceStack
import net.minecraft.server.level.ServerPlayer

/** Operators and the host of a singleplayer world, even without cheats */
val CommandSourceStack.isAdmin get() = AdminCheck.check(permissions())
val ServerPlayer.isAdmin get() = createCommandSourceStack().isAdmin
