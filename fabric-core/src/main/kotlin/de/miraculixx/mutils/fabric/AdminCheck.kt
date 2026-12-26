package de.miraculixx.mutils.fabric

import com.mojang.serialization.MapCodec
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.resources.Identifier
import net.minecraft.server.permissions.Permission
import net.minecraft.server.permissions.PermissionCheck
import net.minecraft.server.permissions.PermissionSet

/** Operators and the host of a singleplayer world, even without cheats. Commands use it through `Commands.hasPermission`, vanilla takes no other requirements */
object AdminCheck : PermissionCheck {
    private val host: Permission = Permission.Atom.create(Identifier.fromNamespaceAndPath("mutils", "host"))
    private val codec = MapCodec.unit(this)

    override fun check(source: PermissionSet) = CommandPermissionLevels.LEVEL_GAMEMASTERS.check(source) || source.hasPermission(host)
    override fun codec() = codec

    @JvmStatic
    fun withHost(permissions: PermissionSet): PermissionSet = permissions.union { it == host }
}
