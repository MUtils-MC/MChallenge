package de.miraculixx.mutils.fabric

import com.mojang.brigadier.tree.RootCommandNode
import de.miraculixx.mutils.fabric.mixin.CommandBoxAccessor
import net.minecraft.commands.CommandBox
import net.minecraft.commands.ParseContext

@Suppress("UNCHECKED_CAST")
val <C : ParseContext> CommandBox<C>.root: RootCommandNode<C>
    get() = (this as CommandBoxAccessor<C>).`mutils$dispatcher`().root
