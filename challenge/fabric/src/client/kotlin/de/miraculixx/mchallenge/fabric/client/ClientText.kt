package de.miraculixx.mchallenge.fabric.client

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import de.miraculixx.challenge.api.utils.Icon
import de.miraculixx.mchallenge.fabric.utils.localeOf
import de.miraculixx.mchallenge.fabric.utils.native
import de.miraculixx.mcommons.text.msg
import de.miraculixx.mcommons.text.msgList
import de.miraculixx.mcommons.text.msgString
import net.minecraft.client.Minecraft
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ResolvableProfile
import java.util.UUID

private val locale get() = localeOf(Minecraft.getInstance().languageManager.selected)

fun tr(key: String, vararg input: String): Component = locale.msg(key, input.asList()).native()
fun trString(key: String) = locale.msgString(key)
fun trLines(key: String): Component = locale.msgList(key, inline = "").map { it.native() }
    .reduce { a, b -> Component.empty().append(a).append(CommonComponents.NEW_LINE).append(b) }

fun itemOf(material: String?): ItemStack =
    material?.let { Identifier.tryParse(it.lowercase()) }?.let { ItemStack(BuiltInRegistries.ITEM.getValue(it)) } ?: ItemStack.EMPTY

private val icons = HashMap<Icon, ItemStack>()

/** Item of a challenge icon, player heads get their texture */
fun iconOf(icon: Icon): ItemStack = icons.getOrPut(icon) {
    itemOf(icon.material).apply {
        val texture = icon.texture ?: return@apply
        val properties = PropertyMap(ImmutableMultimap.of("textures", Property("textures", texture)))
        set(DataComponents.PROFILE, ResolvableProfile.createResolved(GameProfile(UUID.nameUUIDFromBytes(texture.toByteArray()), "head", properties)))
    }
}
