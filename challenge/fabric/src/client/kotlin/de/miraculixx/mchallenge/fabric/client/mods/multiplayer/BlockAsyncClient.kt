package de.miraculixx.mchallenge.fabric.client.mods.multiplayer

import de.miraculixx.mchallenge.fabric.client.ClientChallenge
import de.miraculixx.mchallenge.fabric.client.ClientChallengeContext
import de.miraculixx.mchallenge.fabric.mods.multiplayer.BlockAsync
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks
import de.miraculixx.mutils.fabric.client.render.WorldMarks
import de.miraculixx.mutils.fabric.world.FakeBlocks
import de.miraculixx.mutils.fabric.world.PassableBlocks
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import net.minecraft.client.Minecraft
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB

/** Own broken blocks are gone: hidden, passable and replaceable. Blocks others replaced keep their old look. Places where someone died get a red outline */
class BlockAsyncClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    private val removed = HashSet<Long>()
    private val fakes = HashMap<Long, BlockState>()
    private val marks = ctx.state("marks", ListSerializer(BlockAsync.Mark.serializer()), emptyList())
    private val sync = ctx.request("sync", Boolean.serializer())

    init {
        ctx.event("removed", Long.serializer()) {
            removed.add(it)
            update()
        }
        ctx.event("all", ListSerializer(Long.serializer())) {
            removed.clear()
            removed.addAll(it)
            update()
        }
        ctx.event("fakes", MapSerializer(Long.serializer(), Int.serializer())) {
            fakes.clear()
            it.forEach { (pos, id) -> fakes[pos] = Block.stateById(id) }
            HiddenBlocks.setReplaced(ctx.id, HashMap(fakes))
        }
    }

    override fun start() {
        PassableBlocks.setClient(ctx.id, true) { _, pos, _ -> pos.asLong() in removed }
        FakeBlocks.setClient(ctx.id) { _, pos -> fakes[pos.asLong()] }
        sync(true)
    }

    override fun tick() {
        val level = Minecraft.getInstance().level ?: return
        val dimension = level.dimension().identifier().toString()
        WorldMarks.set(ctx.id, marks.value.filter { it.dimension == dimension }.map { WorldMarks.Box(AABB(it.x.toDouble(), it.y.toDouble(), it.z.toDouble(), it.x + 1.0, it.y + 1.0, it.z + 1.0).inflate(0.002), MARK) })
    }

    override fun stop() {
        PassableBlocks.setClient(ctx.id, rule = null)
        FakeBlocks.setClient(ctx.id, null)
        HiddenBlocks.removePositions(ctx.id)
        HiddenBlocks.removeReplaced(ctx.id)
        WorldMarks.remove(ctx.id)
    }

    private fun update() = HiddenBlocks.setPositions(ctx.id, HashSet(removed))

    private companion object {
        const val MARK = 0xFFE02020.toInt()
    }
}
