# Rhythm Craft — Design & Roadmap

Internal working doc for the `RHYTHM_CRAFT` challenge. Not user-facing, not part of the
generated README. Keep in sync while the challenge is in `BETA`.

## Goal

Turn Minecraft into *Crypt of the NecroDancer*. A single global beat drives the world.
Every actor — players, mobs, projectiles — resolves exactly one action per beat, snapped
to the block grid. Nothing moves smoothly.

Rules the implementation must satisfy:

- The block grid is the playing field; a move is a full block, never a partial step.
- Mobs decide and act on the beat, with per-type behaviour (melee closes and hits when
  grid-adjacent; ranged keeps distance and shoots; its arrow travels 2 blocks per beat).
- Player actions are beat-gated too: mining, eating, placing, shooting, attacking.
- Mining resolves instantly on the beat if the tool is correct or the block drops,
  otherwise the attempt is cancelled.
- **If the player skips a beat, the world still advances.** The clock is not driven by
  player input.
- An action attempted off-beat is cancelled.

---

## Current state (as of this doc)

After P0-P2:

```
misc/rhythm/
  DESIGN.md            this doc
  RhythmCraft.kt       Challenge impl: listeners only, no simulation
  RhythmClock.kt       the beat - the only repeating task
  RhythmSettings.kt    beatPeriod / beatWindow / patientMode
  RhythmBar.kt         bossbar visual, rendered by the clock
  input/
    RAction.kt         sealed: Move, Interact
    Timing.kt          PERFECT / GOOD / MISS
  entity/
    ActorRegistry.kt   UUID -> actor, world-change safe
    RLivingEntity.kt   abstract: grid move, fall damage, normalize
    RRandomMovement    random walk mixin
    RMelee.kt          pathfind -> step -> attack        (P3 rewrites)
    RAnimal.kt         random walk
    RPlayer.kt         action queue, attribute freeze
    RUnknown.kt        stub
```

After P3 the layout matches the target, with `RhythmContext` added to carry the settings and
the projectile registry to every actor:

```
misc/rhythm/
  DESIGN.md  RhythmCraft.kt  RhythmClock.kt  RhythmSettings.kt  RhythmContext.kt  RhythmBar.kt
  input/      RAction.kt  Timing.kt
  grid/       RhythmGrid.kt  StepResult.kt
  telegraph/  Telegraph.kt  DisplayTelegraph.kt  TelegraphColor.kt
  entity/     RActor.kt  RPlayer.kt  RMob.kt  RIntent.kt
              RMelee.kt  RRanged.kt  RAnimal.kt  RUnknown.kt
              RProjectile.kt  ActorRegistry.kt  ProjectileRegistry.kt
```

`Challenges.kt` -> `RHYTHM_CRAFT -> mapOf()` (no settings). Tags `HARD, BETA`.

### Missing resource pack

**Decided: keep the custom font; the pack gets rebuilt separately.** The glyph constants
stay in `RhythmBar.kt` as-is and the bar renders as tofu until the pack exists.

The bar glyphs `\uE001`-`\uE006` (`RhythmBar.kt:14-19`) have no
provider. The pack is **not in the repo, not in git history, not under `run/`**.
`RhythmCraft` implements none of `RPCustom` / `RPCustomLink` / `RPBossBarRemover`, and
`ResourcePackManager.Pack` only knows `HIDE_BOSS_BAR`. `RPCustom.createRPStructure()`
creates `blockstates/textures/models` only — no `font/` directory — so it was never
generated in-code either. The pack has to be rebuilt from scratch (5 glyphs plus
`assets/minecraft/font/default.json`) and hosted, or the custom font dropped.

---

## Known bugs (fix independently of the redesign)

_Status: all fixed._

| Location | Bug |
|---|---|
| `RLivingEntity.kt:89` | `moveDirection` returns `isOccupied`, but `RhythmCraft.kt:154` reads it as `isSuccessful` and plays the fail sound on `!isSuccessful`. Inverted — the sound fires on success. |
| `RhythmCraft.kt:54` | `world.livingEntities` includes players. They are wrapped as `RUnknown`, so `onSpawn()` applies `setAI(false)`, `isGlowing = true` and a visible custom name to players. |
| `RhythmCraft.kt:86` | `unregister()` calls `player.onSpawn()` instead of `player.stop()`. Gravity is never restored on pause. |
| `RhythmCraft.kt:243` | `onJoin` builds an `RPlayer` but never calls `onSpawn()` and never `bar.show(p)`. A joining player keeps gravity and gets no bar. |
| `RhythmCraft.kt:43` | No `PlayerQuitEvent` handler; `players` leaks stale `Player` references. |
| `RhythmBar.kt:39` | The task starts in the field initializer and is never cancelled — it outlives the challenge, one leak per instantiation. |
| `RhythmBar.kt:39` | `task(sync = false, ...)` mutates an Adventure `BossBar` off the main thread. |
| `RhythmCraft.kt:42` | `tickingEntities` is keyed by `World`; an entity changing world is never migrated and never removed. |
| `RhythmCraft.kt:249` | Only `CreatureSpawnEvent` is handled. Entities arriving via chunk load are never registered (`EntityAddToWorldEvent`) and never deregistered (`EntityRemoveFromWorldEvent`). |
| `RLivingEntity.kt:31` | `checkDead()` tests `isDead` only; stale references after a chunk unload are not caught (needs `isValid`). |
| `RMelee.kt:42` | The mob moves *and* attacks in the same beat; the attack should replace the move. `getNearbyPlayers(2.0)` is a sphere test, not grid adjacency. |
| `RMelee.kt:24` | A full `findPath` runs every beat for every mob — O(mobs x A*) per beat. |

---

## Architectural faults vs. the goal

_Status: 1-7 and 10 are fixed by P1-P3. 8, 9 and 11 are still open — see the roadmap._

1. **No clock.** `tick()` is called from the event handlers (`onMove`, `onInteract`,
   `onBlockPlace`, `onBlockBreak`, `onHit`). The world only advances when a player acts,
   so "skip a beat and the world still moves" is impossible. The challenge is currently
   turn-based, not rhythm-based. `RhythmBar` runs a second, unrelated 1-tick task, so the
   visual beat and the simulation beat are independent clocks.
2. **No beat window.** Nothing tests whether an action landed on the beat.
   `inputCooldown` (`RhythmCraft.kt:145`) is a 5-tick debounce, not a timing gate.
3. **Wrong input source.** Direction is inferred from the `from -> to` delta of
   `PlayerMoveEvent`, which breaks on knockback, diagonals, sneak, ice and pistons, and
   loses the input entirely when the player is walking into a wall (no delta, no event).
   `PlayerInputEvent` + `org.bukkit.Input` (`isForward/isBackward/isLeft/isRight/isJump/
   isSneak/isSprint`, present in the pinned paper-api) is the correct primitive.
4. **Wrong freeze mechanism.** `player.velocity = Vector()` fights the client every tick.
   The attributes `MOVEMENT_SPEED`, `JUMP_STRENGTH` and `STEP_HEIGHT` set to 0 are applied
   client-side, so the player never rubber-bands.
5. **`RLivingEntity` conflates concerns** — movement, fall physics, fall damage, facing and
   collision in one method, shared between players and mobs behind a `freeMode` flag. There
   is no separation between deciding an action and performing it.
6. **No intent or telegraph model.** No `beatInterval`, no `beatOffset`, no queued action.
   NecroDancer's readability comes from seeing what a mob will do on the next beat; here
   everything is glowing (`RLivingEntity.kt:22`), which is noise rather than signal.
7. **No projectiles.** `onShoot` only rescales the player's arrow velocity. There is no
   grid-stepped projectile and no ranged mob brain.
8. **Block breaking not implemented.** `onBlockBreak` only calls `tick()`. Vanilla mining is
   a multi-tick progress bar and is incompatible with the beat grid.
9. **Vanilla 20 tps still runs underneath** — hunger, regeneration, potion ticks, crop
   growth, mob spawning, fire. `RLivingEntity.tick():11` manually damages burning entities
   while vanilla fire ticks also apply, so burning does double damage.
10. **Multiplayer unhandled** (`RhythmCraft.kt:160`). A global clock resolves this for free.
11. **No settings.**

---

## Target architecture

### Layer 1 — `RhythmClock`

The missing spine. One sync repeating task at period 1 driving both the bar and the world.

```kotlin
class RhythmClock(private val beatPeriod: Int, private val window: Int) {
    var beat = 0L; private set
    private var phase = 0            // 0..beatPeriod-1

    fun onBeatWindow(): Boolean =
        phase <= window || phase >= beatPeriod - window

    fun grade(): Timing = when {
        phase == 0 -> Timing.PERFECT
        onBeatWindow() -> Timing.GOOD
        else -> Timing.MISS
    }
}
```

Fixed resolution order every beat:

1. `bar.beat()`
2. resolve queued **player** actions (all players at once — multiplayer falls out here)
3. step **projectiles** (n blocks per beat)
4. **mobs**: `act()` the intent committed last beat, then `decide()` the next one
5. beat-scoped world upkeep (fire, hunger, regeneration when the world is frozen)

`beatPeriod` comes from settings, replacing the hardcoded `speed = 10`
(`RhythmCraft.kt:44`).

### Layer 2 — input capture

Replaces `onMove` entirely.

```
PlayerInputEvent    -> yaw + Input      -> RAction.Move(N/E/S/W)
PlayerInteractEvent                     -> RAction.Use / Attack
BlockDamageEvent                        -> RAction.Break
```

The handler never executes the action; it calls `rPlayer.queue(action, clock.grade())`.

- `MISS` -> cancel the event, play the fail sound, apply the miss penalty
- `GOOD` / `PERFECT` -> store as `pendingAction`, executed by the clock on the beat

The player is frozen through attributes, so `PlayerMoveEvent` degrades to a cheap guard
against residual movement instead of being the input path.

### Layer 3 — grid utilities

Extracted from `RLivingEntity`, pure and testable:

```kotlin
object RhythmGrid {
    fun resolveStep(from: Block, dir: BlockFace, canStepUp: Boolean): StepResult
    fun isOccupied(block: Block): Boolean
    fun adjacent(a: Block, b: Block): Boolean   // real grid adjacency, not a sphere
}
```

`calculateHeight` and `checkFallDamage` move here. Falling becomes an explicit per-beat
actor state rather than a side effect of `moveDirection`.

### Layer 4 — entity brains

```
RActor (abstract)
  |- RPlayer          intent from the input queue
  |- RMob (abstract)  intent from AI
       |- RMelee      chase -> telegraph -> attack when grid-adjacent
       |- RRanged     kite to distance 3-5, telegraph, spawn RProjectile
       |- RAnimal     random walk / flee
       |- RUnknown    frozen
```

Two phases per beat replace the single `tick()`:

```kotlin
abstract class RMob(entity: LivingEntity) : RActor(entity) {
    var intent: RIntent = RIntent.Idle
    open fun decide(ctx: BeatContext)   // pick the next intent, show the telegraph
    open fun act(ctx: BeatContext)      // execute the intent decided last beat
    open val beatInterval: Int = 1      // zombie 1, slow mob 2
    var beatOffset: Int = 0
}
```

The telegraph is what makes the challenge readable.

**Minecraft's coloured debug markers no longer exist.** The obvious tool for this would be
the debug marker payload — highlight a block, given colour, given lifetime in ms — but the
debug protocol was replaced in 26.2 by `net.minecraft.util.debug.DebugSubscriptions`. That
registry has no marker entry (bees, brains, goals, paths, POIs, raids, structures, redstone
orientations, neighbour and game events — no markers), and every entry only reaches clients
that opt in with `ServerboundDebugSubscriptionRequestPacket`, which a normal client never
sends. The one highlight packet left, `ClientboundGameTestHighlightPosPacket`, carries two
`BlockPos` and nothing else: no colour, no lifetime.

The stand-in is `telegraph/DisplayTelegraph` — a `BlockDisplay` flattened to a thin tile
(`scale 0.96 x 0.02 x 0.96`) on the floor of the marked cell, brightness pinned so it reads
in the dark. One display per mob, teleported rather than respawned, dropped when the mob has
nothing to announce. Lifetime is "until the next beat", which is what we actually want and is
cleaner than a millisecond timeout.

The tile does **not** glow — an outline on the floor next to a mob reads as clutter. That
rules out stained glass, which is close to invisible at tile thickness, so the tile is opaque
concrete instead.

The `Telegraph` interface exists so this is a one-class swap if a better mechanism turns up.
Displays are non-persistent, but a hard crash can still strand them, so `DisplayTelegraph.sweep`
runs over every world on challenge start and removes any tagged with the challenge's PDC key.

Colours are a deliberately small set (`TelegraphColor`): yellow move, red attack, orange shoot.

### Layer 5 — `RProjectile`

Registry keyed by UUID. `setGravity(false)`, velocity zeroed, teleported `blocksPerBeat`
along its direction each beat (2 for arrows), hit-testing every block traversed.

### Layer 6 — world policy

**Decided: freeze by default, release a fixed slice of vanilla ticks per beat, and give the
systems that matter custom beat behaviour.**

Paper exposes exactly this shape through `Bukkit.getServerTickManager()`
(`org.bukkit.ServerTickManager`):

```kotlin
tickManager.isFrozen = true                      // on challenge start
tickManager.stepGameIfFrozen(settings.ticksPerBeat)   // once per beat
```

`stepGameIfFrozen(n)` runs exactly `n` world ticks and re-freezes. With `ticksPerBeat` at 1
the world advances one vanilla tick per beat: crops, weather and fire crawl instead of
running in real time, and everything stays legible against the grid. Raising it trades
NecroDancer purity for a more normal-feeling world, so it belongs in the settings.

Two things this does *not* cover, which need custom per-beat handling on top:

- Systems that should advance once per beat regardless of `ticksPerBeat` — hunger,
  regeneration, potion durations. Drive them from the clock.
- Systems that should not advance at all — mob spawning is better done by the challenge so
  spawns land on grid cells.

**Unverified and must be checked on a dev server before this phase is built:** whether the
Bukkit scheduler still runs while the tick manager is frozen. The freeze is applied inside
the level tick rather than by skipping `tickChildren`, so plugin tasks are expected to keep
running — but if they do not, `RhythmClock` stalls along with the world and the clock has to
move to `ServerTickStartEvent` or an async driver. This is the single biggest risk in the
phase; test it first.

Note also that a frozen server ignores `ticksPerBeat` for anything the challenge teleports
itself; actor movement is already driven by the clock and is unaffected by the freeze.

### Layer 7 — target file layout

```
misc/rhythm/
  DESIGN.md             this doc
  RhythmCraft.kt        challenge wiring only (~80 lines, down from 255)
  RhythmClock.kt        beat authority
  RhythmBar.kt          driven by the clock, no own task, has stop()
  RhythmSettings.kt     parsed settings
  input/
    RhythmInput.kt      PlayerInputEvent -> RAction
    RAction.kt          sealed: Move / Attack / Break / Place / Use / Wait
    Timing.kt           PERFECT / GOOD / MISS
  grid/
    RhythmGrid.kt
    StepResult.kt
  entity/
    RActor.kt  RPlayer.kt  RMob.kt  RMelee.kt  RRanged.kt  RAnimal.kt  RUnknown.kt
    RProjectile.kt
    ActorRegistry.kt      UUID -> RActor, world-change safe, add/remove events
```

---

## Roadmap

### P0 — bug fixes (done)

Cheap and independent of the redesign.

- [x] `moveDirection` now returns `hasMoved` (whether the block actually changed) instead of
      `isOccupied`, so the fail sound fires on a blocked step rather than on a successful one.
- [x] Players are skipped in the `start()` world sweep, so they are no longer wrapped as
      `RUnknown` and no longer lose their AI or gain a glow.
- [x] `unregister()` calls `player.stop()`; `stop()` restores every player before clearing
      the map.
- [x] `onJoin` freezes the joining player and shows them the bar.
- [x] `onQuit` removes the player, restores them and hides the bar.
- [x] `RhythmBar` has `start()` / `stop()`; the task is no longer created in a field
      initializer and is cancelled with the challenge.
- [x] The bar task runs sync.
- [x] `checkDead()` also tests `isValid`, catching entities removed by a chunk unload.

Still open from the bug table, deferred to the phase that owns them: the world-keyed
registry and the missing `EntityAddToWorldEvent` / `EntityRemoveFromWorldEvent` (P1), and
the `RMelee` move-and-attack, sphere-adjacency and per-beat pathfinding problems (P3).

### P1 — the clock (done)

The single biggest gap: this is what makes the world act while the player idles.

- [x] `RhythmClock` owns the only repeating task. `beat`, `phase`, `grade()`, `isLate()`,
      and `requestBeat()` for patient mode.
- [x] `RhythmSettings` holds `beatPeriod`, `beatWindow` and `patientMode`; the hardcoded
      `speed = 10` is gone.
- [x] `tick()` no longer exists — no event handler advances the world any more. `onBeat()`
      resolves players, then actors.
- [x] `RhythmBar.render(phase)` is called by the clock; the bar has no task of its own and
      is aligned to the beat by construction rather than by luck.
- [x] `ActorRegistry` keyed by UUID only, so an entity changing world keeps its wrapper.
- [x] `EntityAddToWorldEvent` / `EntityRemoveFromWorldEvent` replace `CreatureSpawnEvent`.
      Removal restores the entity, so a chunk unload no longer persists `NoAI` to disk —
      that was an unlogged bug: mobs frozen at unload stayed frozen forever.

### P2 — input rewrite (done)

Multiplayer works from here on.

- [x] `input/RAction.kt` (`Move`, `Interact`) and `input/Timing.kt` (`PERFECT`/`GOOD`/`MISS`).
- [x] Movement comes from `PlayerInputEvent` + yaw. The move delta heuristic and
      `inputCooldown` are gone, so walking into a wall now registers as an action.
- [x] Only a *newly pressed* direction counts. Holding a key does not act every beat, and an
      unrelated input change (sneak, sprint, jump) no longer re-fires the held direction —
      `PlayerInputEvent` fires on any state change, which would otherwise double-act.
- [x] Players are frozen with transient `MULTIPLY_SCALAR_1` modifiers of -1 on
      `MOVEMENT_SPEED`, `JUMP_STRENGTH` and `STEP_HEIGHT`. Transient so a crash cannot leave
      a player crippled, and a scalar so removal restores the original value exactly. The
      per-tick `velocity = Vector()` nulling is gone.
- [x] `onMove` is now only a guard for what the attributes do not cover (knockback, liquids,
      pistons), and skips `PlayerTeleportEvent` so it does not fight our own beat teleports.
- [x] `RPlayer.queue()` / `resolve()`: input queues, the clock performs. An input landing just
      *after* a beat is performed immediately for that beat rather than held for the next one,
      which is what makes the window feel symmetric.
- [x] `MISS` cancels the event, plays the fail sound and resets `combo`. Sitting a beat out
      also resets it.
- [x] Interactions, block break, block place and melee hits are beat-gated through `gate()`.
      Their *effects* are still vanilla — P4 moves them onto the beat.

Not done here: `RAction.Interact` is a placeholder that only consumes the beat slot.

### P3 — brains (done)

- [x] `grid/RhythmGrid` + `grid/StepResult` hold every block rule as pure functions:
      `resolveStep`, `isAdjacent` (4-neighbour, same layer), `distance` (Chebyshev),
      `isAligned`, `towards` / `secondary` / `away`, `yawOf`.
- [x] `RLivingEntity` is now `RActor`, with `RMob` between it and the brains. `RRandomMovement`
      is gone; wandering is a helper on `RMob`.
- [x] `RMob` splits the beat into `act(intent)` then `decide()`, one beat apart, with
      `beatInterval` and a per-mob `beatOffset` so same-interval mobs do not act in lockstep.
- [x] `RIntent`: `Idle` / `Step` / `Attack` / `Shoot`.
- [x] Telegraphs replace the blanket glow — the mob's `isGlowing` and visible custom name are
      gone, along with `RMelee`'s debug name strings.
- [x] `RMelee`: attack *replaces* the step, adjacency is grid adjacency, and the per-beat A*
      is gone (see below).
- [x] `RRanged` for skeletons and pillagers: backs off inside `rangedMinDistance`, closes in
      past `rangedMaxDistance`, and only fires down a cardinal line.
- [x] `RProjectile` + `ProjectileRegistry`: arrows cross `arrowBlocksPerBeat` cells per beat,
      checking every cell on the way. Player bow shots are adopted onto the grid; mob shots
      are launched by `RMob`.
- [x] `RAnimal` acts every other beat so passive mobs do not clutter the field.

**Routing is greedy, not A\*.** `stepTowards` takes the dominant axis and falls back to the
other when blocked. Mobs bump into walls and can be led around corners, which is what the
genre expects — and it removes both the per-mob per-beat `findPath` cost and the open
question of whether `Mob.getPathfinder()` even works with `setAI(false)`. Proper routing is
deferred rather than done badly.

**A shot covers its first span immediately.** `ProjectileRegistry.adopt` runs the projectile's
first beat as it takes it on, so the arrow leaves the shooter's cell on the beat it was fired
rather than hanging there until the next one. It travels one span per beat from then on.

### P3 fixes (from the first play test)

- [x] **Telegraph tiles no longer glow.** `isGlowing` and `glowColorOverride` are gone and
      `TelegraphColor` carries a material only.
- [x] **Ranged mobs paced back and forth instead of firing.** Inside the range band an
      unaligned `RRanged` called `stepTowards`, which walks the *dominant* axis — that shortens
      the Chebyshev distance without ever lining the mob up, so it dropped under
      `rangedMinDistance`, backed off, and repeated. `stepAligning` takes the *minor* axis
      instead: it is the one that has to reach zero for the cells to line up, and it leaves
      the distance untouched, so the band cannot be crossed while aligning.
- [x] **Arrows hung in the air.** Two causes. `RProjectile` read its cell back off the entity
      each beat, so anything that stopped the entity once also froze the next target cell and
      the arrow was stuck for good — the cell is now tracked in the object. And vanilla
      `AbstractArrow` marks itself in-ground as soon as it stops moving and returns out of its
      own tick, so adopted projectiles now get `setNoPhysics(true)`, which also stops them
      running vanilla collisions alongside the grid ones. Arrows additionally expire after
      `arrowLifetimeBeats`; before, a shot that met nothing flew forever.
- [x] **Attacks are spaced.** `RMob` holds an `attackCooldown` of `attackCooldownBeats`, so no
      mob attacks or shoots on two consecutive beats. Melee mobs hold their cell through the
      recovery beat rather than backing off, which keeps the wind-up readable.

### P4 — player actions (done)

The rule the challenge asks for is "an on-beat attempt succeeds instantly, an off-beat one is
cancelled" — not "an off-beat attempt is held until the beat". So these actions stay with
vanilla and the beat only gates them: `gate()` cancels the event outside the window and
consumes the player's action slot inside it. That keeps every vanilla side effect (drops,
durability, sounds, block updates, other plugins' events) rather than reimplementing them.

- [x] Block breaking. `BlockDamageEvent` decides: refused outright unless the held tool is
      preferred for the block or the block would drop something for it, then gated, then
      `instaBreak = true`. `BlockBreakEvent` only passes the break that the dig authorised in
      the same tick (`RPlayer.grantBreak` / `consumeBreak`), so nothing mines its way through
      off the beat.
- [x] Block placing on beat.
- [x] Eating finishes on the beat instead of over the vanilla use duration. The interact is
      cancelled so no 32-tick use starts, and the item's own finish handler runs; whatever it
      leaves behind (bowl, bottle) goes back to the hand, or the inventory, or the floor.
- [x] Bow and crossbow. The crossbow loads on one beat and fires on another; a bow draws the
      vanilla way and only its release is gated, in `onShoot`. Either way the shot is adopted
      onto the grid, so draw force does not decide the damage — `arrowDamage` does.
- [x] Melee attack on beat, via `EntityDamageByEntityEvent`.

**Players get an attack speed bonus, not a penalty.** One swing per beat (10 ticks) is faster
than a sword recharges (12.5), so every beat-timed hit would otherwise land at partial
strength — the opposite of what beat-timing is supposed to reward. `RPlayer.freeze` adds a
transient `ATTACK_SPEED` modifier alongside the movement freeze so a swing is always fully
charged by the next beat.

### P4 fixes (from the second play test)

- [x] **More than one action per beat.** `queue` returned true unconditionally. Late inputs
      after the slot was spent fell through to `pending`, and a second early input simply
      overwrote the first - while vanilla had already resolved both. It now refuses an input
      whose beat is spoken for. The one exception is swapping a queued step for another step:
      `RAction.immediate` marks the actions vanilla has already carried out, and only the
      non-immediate ones can still be replaced.
- [x] **Holding the mine button broke a block per tick.** A dig does *not* fire
      `BlockDamageEvent` once per press, as assumed: an instant break makes the client move
      straight to the next block and send a fresh one. The one-action-per-beat rule above is
      what bounds it; there is no separate mining cooldown.
- [x] **`ConcurrentModificationException` in `ActorRegistry.beatAll`.** A mob acting kills,
      spawns and removes entities, and each of those re-enters the registry through
      `EntityAddToWorldEvent` / `EntityRemoveFromWorldEvent` while the map was being iterated.
      Iterates a snapshot now, `clear()` too.
- [x] **"Refusing to update position ... processing a section status update".** Actors were
      normalised inside `EntityAddToWorldEvent`, which fires while the chunk section is still
      updating, and the server rejects a teleport there. `onSpawn` no longer moves anything;
      `RActor.normalizeIfNeeded` snaps the actor onto the grid on its first beat instead.

### P5 — polish

- [ ] Settings: `beatPeriod` / BPM, beat window, miss penalty, `freezeWorld`, telegraphs on
      or off, music on or off. Fill `Challenges.getDefaultSettings()`.
- [ ] World policy implementation (see Layer 6).
- [ ] Rebuild the resource pack and wire it through `RPCustomLink`.
- [ ] Update `data/challenges.json` and `data/language/mchallenge/en.yml`, regenerate the
      README.
- [ ] Drop the `BETA` tag.

---

## Decisions

1. **Resource pack** — keep the custom font. The pack is rebuilt separately and wired
   through `RPCustomLink` in P5; until then the bar renders as tofu.
2. **World policy** — freeze the world and release a fixed slice of vanilla ticks per beat
   via `ServerTickManager`, with custom beat behaviour for the systems that matter. See
   Layer 6.
3. **Beat spacing** — a fixed `beatPeriod` setting. Note-block backing tracks come later and
   will be authored against it, so keep it a single source of truth on `RhythmSettings`.
4. **Miss penalty** — the action is cancelled, the world carries on, and the player's combo
   resets. What a combo *awards* is still undefined; P2 only counts and breaks it. A
   `patientMode` setting (NecroDancer's no-beat mode) makes the world wait for the player
   instead, for an easy mode.
5. **Scope** — GUI-driven actions (crafting, chests, inventories) stay vanilla. Only
   world-affecting actions are beat-gated.

### Still open

- **Patient mode with several players.** P2 fires the beat as soon as *any* player queues an
  action. Waiting for every player is the other option, and would need a timeout so one AFK
  player cannot stall the game.
- **What a combo awards.** Nothing consumes `RPlayer.combo` yet.
- **Mobs cannot route around large obstacles** (greedy stepping, see P3). Decide whether that
  is the intended difficulty or wants real pathing.
- **`RRanged` covers skeletons and pillagers only.** Blazes, ghasts, witches and trident
  drowned still fall through to `RMelee`.
- **Does the Bukkit scheduler run while the tick manager is frozen?** Blocks P5 — see Layer 6.
