package de.miraculixx.mchallenge.fabric.client

import de.miraculixx.mchallenge.fabric.utils.localeOf
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.msgList
import de.miraculixx.mcommons.text.msgString
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack

private val locale get() = localeOf(Minecraft.getInstance().languageManager.selected)

fun tr(key: String, vararg input: String): Component = locale.msg(key, input.asList()).native()
fun trString(key: String) = locale.msgString(key)
fun trLines(key: String): Component = locale.msgList(key, inline = "").map { it.native() }
    .reduce { a, b -> Component.empty().append(a).append(CommonComponents.NEW_LINE).append(b) }

fun itemOf(material: String?): ItemStack =
    material?.let { Identifier.tryParse(it.lowercase()) }?.let { ItemStack(BuiltInRegistries.ITEM.getValue(it)) } ?: ItemStack.EMPTY
