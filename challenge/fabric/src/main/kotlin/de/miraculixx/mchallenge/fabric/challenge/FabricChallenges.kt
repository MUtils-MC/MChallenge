package de.miraculixx.mchallenge.fabric.challenge

import de.miraculixx.mchallenge.fabric.mods.force.*
import de.miraculixx.mchallenge.fabric.mods.misc.*
import de.miraculixx.mchallenge.fabric.mods.multiplayer.*
import de.miraculixx.mchallenge.fabric.mods.randomizer.*
import de.miraculixx.mchallenge.fabric.mods.simple.*
import de.miraculixx.mchallenge.fabric.mods.worldChanging.*
import de.miraculixx.mchallenge.modules.challenges.Challenges
import de.miraculixx.mutils.fabric.network.ClientSupport

/** Only challenges listed here exist on Fabric */
object FabricChallenges {
    private class Entry(val clientSupport: ClientSupport, val factory: (ChallengeContext) -> FabricChallenge)

    private val entries = HashMap<Challenges, Entry>()

    init {
        register(Challenges.HP_DRAIN, ClientSupport.OPTIONAL, ::HPDrain)
        register(Challenges.WORLD_DECAY, ClientSupport.REQUIRED, ::WorldDecay)
        register(Challenges.LOW_VISION, ClientSupport.REQUIRED, ::LowVision)
        register(Challenges.BOOST_UP, ClientSupport.OPTIONAL, ::BoostUp)
        register(Challenges.DAMAGE_MULTIPLIER, ClientSupport.OPTIONAL, ::DamageMultiplier)
        register(Challenges.NO_DOUBLE_KILL, ClientSupport.NONE, ::NoDoubleKill)
        register(Challenges.DISABLED, ClientSupport.OPTIONAL, ::Disabled)
        register(Challenges.SNEAK_SPAWN, ClientSupport.NONE, ::SneakSpawn)
        register(Challenges.STAY_AWAY, ClientSupport.OPTIONAL, ::StayAway)
        register(Challenges.RIGHT_TOOL, ClientSupport.OPTIONAL, ::RightTool)
        register(Challenges.DAMAGER, ClientSupport.OPTIONAL, ::Damager)
        register(Challenges.TICK_RATE, ClientSupport.OPTIONAL, ::TickRate)
        register(Challenges.DAMAGE_DUELL, ClientSupport.NONE, ::DamageDuell)
        register(Challenges.HIT_ORDER, ClientSupport.OPTIONAL, ::HitOrder)
        register(Challenges.RUN_RANDOMIZER, ClientSupport.OPTIONAL, ::RunRandomizer)
        register(Challenges.RANDOMIZER_DAMAGE, ClientSupport.NONE, ::RandomizerDamage)
        register(Challenges.RANDOMIZER_CHESTS, ClientSupport.NONE, ::RandomizerChests)
        register(Challenges.FORCE_COLLECT, ClientSupport.OPTIONAL, ::ForceCollect)
        register(Challenges.ITEM_HUNT, ClientSupport.OPTIONAL, ::ItemHunt)
        register(Challenges.MOB_HUNT, ClientSupport.OPTIONAL, ::MobHunt)
        register(Challenges.DEATH_HUNT, ClientSupport.OPTIONAL, ::DeathHunt)
        register(Challenges.AREA_TIMER, ClientSupport.OPTIONAL, ::AreaTimer)
        register(Challenges.TRAFFIC_LIGHT, ClientSupport.OPTIONAL, ::TrafficLight)
        register(Challenges.ANVIL_CRUSHER, ClientSupport.OPTIONAL, ::AnvilCrusher)
        register(Challenges.BLOCK_WALL, ClientSupport.OPTIONAL, ::BlockWall)
        register(Challenges.CHUNK_BLOCK_BREAK, ClientSupport.NONE, ::ChunkBlockBreak)
        register(Challenges.CHUNK_FLATTENER, ClientSupport.OPTIONAL, ::ChunkFlattener)
        register(Challenges.CHUNK_DECAY, ClientSupport.OPTIONAL, ::ChunkDecay)
        register(Challenges.CHUNK_CLEARER, ClientSupport.NONE, ::ChunkClearer)
        register(Challenges.STACK_LIMIT, ClientSupport.OPTIONAL, ::StackLimit)
        register(Challenges.FLY, ClientSupport.OPTIONAL, ::Fly)
        register(Challenges.MIRROR, ClientSupport.OPTIONAL, ::Mirror)
        register(Challenges.RANDOMIZER_BLOCK, ClientSupport.NONE, ::RandomizerBlock)
        register(Challenges.RANDOMIZER_ENTITY, ClientSupport.NONE, ::RandomizerEntity)
        register(Challenges.RANDOMIZER_MOBS, ClientSupport.NONE, ::RandomizerMobs)
        register(Challenges.MOB_BLOCKS, ClientSupport.NONE, ::MobBlocks)
        register(Challenges.ITEM_DECAY, ClientSupport.OPTIONAL, ::ItemDecay)
        register(Challenges.VAMPIRE, ClientSupport.OPTIONAL, ::Vampire)
        register(Challenges.IN_TIME, ClientSupport.OPTIONAL, ::InTime)
        register(Challenges.PARTNER_ITEMS, ClientSupport.OPTIONAL, ::PartnerItems)
        register(Challenges.NO_SAME_ITEM, ClientSupport.OPTIONAL, ::NoSameItem)
        register(Challenges.RIVALS_COLLECT, ClientSupport.OPTIONAL, ::RivalsCollect)
        register(Challenges.COLLECT_BATTLE, ClientSupport.OPTIONAL, ::CollectBattle)
        register(Challenges.MINUTE_BATTLE, ClientSupport.OPTIONAL, ::MinuteBattle)
        register(Challenges.TRON, ClientSupport.OPTIONAL, ::Tron)
        register(Challenges.SNAKE, ClientSupport.OPTIONAL, ::Snake)
        register(Challenges.BORDER, ClientSupport.OPTIONAL, ::Border)
        register(Challenges.CHUNK_SYNC, ClientSupport.NONE, ::ChunkSync)
        register(Challenges.CHECKPOINTS, ClientSupport.NONE, ::Checkpoints)
        register(Challenges.LIMITED_SKILLS, ClientSupport.REQUIRED, ::LimitedSkills)
        register(Challenges.ROCKET, ClientSupport.REQUIRED, ::Rocket)
        register(Challenges.BLOCK_WORLD, ClientSupport.NONE, ::BlockWorld)
        register(Challenges.MINEFIELD_WORLD, ClientSupport.NONE, ::MinefieldWorld)
        register(Challenges.RANDOMIZER_BIOMES, ClientSupport.NONE, ::RandomizerBiomes)
        register(Challenges.ONE_BIOME, ClientSupport.OPTIONAL, ::OneBiome)
        register(Challenges.MLG, ClientSupport.OPTIONAL, ::MLG)
        register(Challenges.DIM_SWAP, ClientSupport.OPTIONAL, ::DimSwap)
        register(Challenges.CHUNK_RANDOMIZER, ClientSupport.OPTIONAL, ::ChunkRandomizer)
        register(Challenges.GRAVITY, ClientSupport.OPTIONAL, ::Gravity)
        register(Challenges.GHOST, ClientSupport.REQUIRED, ::Ghost)
        register(Challenges.BLOCK_ASYNC, ClientSupport.REQUIRED, ::BlockAsync)
    }

    val available get() = Challenges.entries.filter { it in entries }

    fun register(challenge: Challenges, clientSupport: ClientSupport, factory: (ChallengeContext) -> FabricChallenge) {
        entries[challenge] = Entry(clientSupport, factory)
    }

    /** For tests: [challenge] runs [factory] until the returned function is called */
    fun takeOver(challenge: Challenges, clientSupport: ClientSupport, factory: (ChallengeContext) -> FabricChallenge): () -> Unit {
        val old = entries[challenge]
        register(challenge, clientSupport, factory)
        return { if (old != null) entries[challenge] = old else entries.remove(challenge) }
    }

    fun find(name: String) = available.firstOrNull { it.name.equals(name, true) }
    fun clientSupport(challenge: Challenges) = entries[challenge]?.clientSupport ?: ClientSupport.NONE
    fun create(ctx: ChallengeContext) = entries.getValue(ctx.challenge).factory(ctx)
}
