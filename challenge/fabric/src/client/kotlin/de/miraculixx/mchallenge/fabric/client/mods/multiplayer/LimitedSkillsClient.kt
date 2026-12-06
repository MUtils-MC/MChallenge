package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.client.tr
import de.miraculixx.mchallenge.fabric.mods.multiplayer.LimitedSkills.Role
import de.miraculixx.mutils.fabric.client.render.EntityMarks
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.StringWidget
import net.minecraft.client.gui.layouts.LinearLayout
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player

/** Who may hurt mobs does not see them. Without random roles a screen asks for the role until all players have one */
class LimitedSkillsClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    val role = ctx.state("role", Role.serializer().nullable, null) { update() }
    val picks = ctx.state("picks", MapSerializer(String.serializer(), Role.serializer()), emptyMap())
    private val locked = ctx.state("locked", Boolean.serializer(), false) { update() }
    private val pick = ctx.request("pick", Role.serializer())

    override fun start() = update()
    override fun paused(paused: Boolean) = update()

    override fun stop() {
        EntityMarks.remove(ctx.id)
        if (Minecraft.getInstance().gui.screen() is RoleScreen) Minecraft.getInstance().gui.setScreen(null)
    }

    override fun tick() {
        val mc = Minecraft.getInstance()
        if (locked.value || role.value != null || mc.gui.screen() != null || mc.player == null || ctx.paused) return
        mc.gui.setScreen(RoleScreen(this))
    }

    fun choose(picked: Role) = pick(picked)

    private fun update() {
        if (locked.value && role.value == Role.DAMAGE && !ctx.paused) EntityMarks.hide(ctx.id) { it is LivingEntity && it !is Player && it !is ArmorStand }
        else EntityMarks.remove(ctx.id)
        val mc = Minecraft.getInstance()
        if (locked.value && mc.gui.screen() is RoleScreen) mc.gui.setScreen(null)
    }
}

/** Two roles to pick from, with the players that picked each. Esc opens the pause menu */
class RoleScreen(private val challenge: LimitedSkillsClient) : Screen(tr("fabric.limitedSkills.title")) {
    override fun init() {
        val layout = LinearLayout.vertical().spacing(8)
        layout.defaultCellSetting().alignHorizontallyCenter()
        layout.addChild(StringWidget(title, font))
        layout.addChild(StringWidget(tr("fabric.limitedSkills.hint").copy().withStyle(ChatFormatting.GRAY), font))
        val row = layout.addChild(LinearLayout.horizontal().spacing(16))
        Role.entries.forEach { role ->
            val column = row.addChild(LinearLayout.vertical().spacing(4))
            column.defaultCellSetting().alignHorizontallyCenter()
            val name = tr("items.event.LIMITED_${role.name}.n")
            val chosen = challenge.role.value == role
            column.addChild(Button.builder(if (chosen) name.copy().withStyle(ChatFormatting.GREEN) else name) { challenge.choose(role) }.width(140).build())
            challenge.picks.value.filterValues { it == role }.keys.forEach { column.addChild(StringWidget(Component.literal(it).withStyle(ChatFormatting.GRAY), font)) }
        }
        if (challenge.role.value != null) layout.addChild(StringWidget(tr("fabric.limitedSkills.waiting").copy().withStyle(ChatFormatting.YELLOW), font))
        layout.arrangeElements()
        layout.setPosition((width - layout.width) / 2, (height - layout.height) / 2)
        layout.visitWidgets { addRenderableWidget(it) }
    }

    private var shown = challenge.picks.value to challenge.role.value

    override fun tick() {
        val now = challenge.picks.value to challenge.role.value
        if (now != shown) {
            shown = now
            rebuildWidgets()
        }
    }

    override fun onClose() = minecraft.gui.setScreen(PauseScreen(true))
    override fun isPauseScreen() = false
}
