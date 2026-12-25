# MChallenge on Fabric: plan

## Short version

- We build a Fabric mod that runs on both server and client. It will replace the Paper plugin later.
- It starts with 61 of the 62 challenges. Rhythm Craft is a TODO.
- Estimated work: **about 114 days** for one person. The Timer adds 8–11 at the end. These are rough guesses, not measurements.
- Paper and Fabric get separate challenge code. Paper will probably be retired, so sharing would not pay off.

## Why

A Paper plugin can only change the server. That forces workarounds:
- Hiding blocks needs a generated resource pack.
- Ghost replaces real blocks with scaffolding, for every player.

A mod on both sides can do these things properly. Every challenge must work at least as well as today, and
multiplayer must keep working.

## Decisions

| Topic | Decision |
|---|---|
| Players without the mod | Each challenge decides: mod *not needed*, *optional* or *required* |
| Repo | One repo, separate `paper` and `fabric` folders |
| Premium | The host's account counts. Guests need nothing |
| Login | Through the Minecraft account, verified by the API |
| Custom worlds | Built ourselves, no extra library |
| Anti-cheat | None. It is mostly played among friends |
| MBridge, Challenge-API | Move into this repo |
| Rhythm Craft | TODO, not part of this plan |
| Timer | Moves into this repo, as the last step before release (section 7) |
| Saved progress | Challenges with progress, like the hunts, save it per world |
| Utility commands | `/heal`, `/backpack` and so on: server side and simple |

## 1. What exists today

| | |
|---|---|
| Challenges | 62, of which 19 are free. (`CLAUDE.md` says ~69) |
| Code | About 18,300 lines. 12,700 of them are challenges |
| Tied to Paper | 115 of 131 challenge files |
| Event listeners | 269, for 56 kinds of events. 13 kinds make up 64% |
| Create their own world | 5 challenges |
| Use a resource pack | 5 challenges |

| Part | What happens to it |
|---|---|
| Texts, setting definitions, config format | Reuse |
| MBridge, Challenge-API, Timer-API, MC-Commons | Reuse. They contain no Paper code |
| `ChallengeManager`, `StatusChanger`, `TeamManager` | Reuse with small changes |
| Commands and menus | Rewrite |
| Challenges | Rewrite, same rules |
| Utility commands: heal, backpack, hide/show, invsee, position, rule | Done on Fabric, see "Results of step 3" |
| Competition | Rewrite, after the challenges |
| `/reset` | Done: singleplayer creates the world again in the same folder (game rules, data packs, LAN kept), dedicated servers stop and delete the world on the next start |
| `/experimental-features` | Dropped, not needed anymore |
| Spectator, `/spectate` | Dropped. Already mostly removed and never switched on today |

## 2. Repo layout

```
buildSrc/                     build scripts, based on Veinminer
data/                         texts and sprites, used by both versions
libs/mbridge/                 login code
libs/challenge-api/           same Maven name, so addons keep working
challenge/common/             code without any Paper or Minecraft parts
challenge/paper/              today's code, moved
challenge/fabric/             the new mod
fabric-core/                  shared Fabric tools: packets, HUD, events, worlds
timer/                        later
```

- `common` holds the challenge list, settings, config and team data.
- MC-Commons is used on both sides. KPaper-light stays Paper only, because it is built on Paper.
- Rhythm Craft stays in the shared list, but Fabric hides it.

**Careful when moving Paper**
- `craftReadme` uses paths that depend on the folder.
- `shadowJar` only packs the groups `de.miraculixx` and `dev.jorel`.
- MBridge is built with Ktor 2.3.9 but runs with 3.4.3. Update it.

## 3. The Fabric base

**One session per world.** Today the challenge state is global. In singleplayer you can switch worlds without
closing the game, so old state would leak into the next world. Each world therefore gets its own
`ChallengeSession`, which is thrown away when the world closes.

**Events.** Fabric listeners cannot be removed. So we hook each event once and pass it on only to challenges that
are running. `listen<...>` looks the same as today. Fabric already offers about half of what we need. The rest
(moving, picking up, dropping, placing, crafting, changing damage and so on) needs 15–20 *mixins*: small patches to
Minecraft's own code.

**Menu.** Players with the mod get a real settings screen. Others use `/challenge` commands.

**On-screen display.** Shared pixel art templates with sounds and effects, rules in `challenge/fabric/STYLE.md`. Players
without the mod see a bossbar.

**Custom worlds, no library.** In 26.3 a world needs only a generator and a dimension type, given directly to
`ServerLevel`. Minecraft's list of worlds is private, so one small accessor mixin adds ours. I checked this in the
game's code but have not run it. About 2 days, instead of 4.

**World reset.** On a dedicated server, the mod deletes the world before start, like today. In singleplayer it offers
"new world, same settings".

### Login with the Minecraft account

This uses the same check Minecraft uses when you join a server:

1. The mod asks our API for a random one-time code.
2. The player's game tells Mojang: "I am joining server <code>" (`SessionService.joinServer`).
3. The API asks Mojang whether that really happened (`hasJoined`). Mojang answers with the verified account.
4. The API returns a short-lived token for that account.

The player's secret Minecraft login token goes only to Mojang, **never to our API**.

| Case | What happens |
|---|---|
| Singleplayer / LAN | The hosting player's game does it on world start |
| Dedicated server | It has no account. An admin with the mod runs `/challenge login` once. The server stores the token |
| Renewing | Every hour, like today's check. If the account loses premium, premium turns off |
| Offline or cracked account | Mojang says no, so only free challenges |
| API unreachable | Show a clear message. Suggestion: keep a still valid token working until it expires |

- Never run step 2 while the game is joining a server, or the two checks could overwrite each other.
- `MUtilsBridge` gets this as a second login method. Paper keeps its key login.
- New API endpoints: get code, verify, renew, log out. The token is tied to the account, not to an IP and port.
- About 2 days in the mod. API work is not counted.

## 4. Packets every challenge can use

There is one packet to the client and one to the server. Challenges share them and never register their own.

```kotlin
// Server, in FabricChallenges
register(Challenges.GHOST, ClientSupport.REQUIRED, ::Ghost)

class Ghost(ctx: ChallengeContext) : FabricChallenge(ctx) {
    val phase = ctx.playerState("phase", GhostPhase.serializer(), GhostPhase.NONE)
    val pulse = ctx.event("pulse", Pulse.serializer())
    val toggle = ctx.request("toggle", Toggle.serializer()) { player, msg -> }
}

// Client
ClientChallenges.register("GHOST", ::GhostClient)

class GhostClient(ctx: ClientChallengeContext) : ClientChallenge(ctx) {
    val phase = ctx.state("phase", GhostPhase.serializer(), GhostPhase.NONE)
    val toggle = ctx.request("toggle", Toggle.serializer())

    init {
        ctx.event("pulse", Pulse.serializer()) { pulse -> }
    }
}
```

| The challenge wants to… | It uses |
|---|---|
| Keep a value up to date on the client | `playerState` / `globalState`. Sent again after join, respawn and resume |
| Play a one-time effect | `event` |
| React to a key press | `request` |
| Store data on an entity, chunk or world | Fabric data attachments |

**How the server knows who has the mod.** Before a player enters, the server sends a hello message. A client with the
mod answers with its version. A client that cannot receive it is marked as *vanilla*.

**Built-in rules**, for stability and not against cheating:
- Every packet has a session number, and every challenge start its own number, so leftovers from a stopped challenge are ignored.
- Handlers run on the main thread. A broken packet is logged and skipped.
- Unknown packets are ignored, so slightly older clients can still join.
- Addons use the same calls under their own name.

| Situation | Result |
|---|---|
| Starting a *required* challenge with a vanilla player online | Refused. Chat names the missing players |
| Vanilla player joins while one is running | Kicked with an explanation and link, or let in as spectator (option) |
| *Optional* challenge with a vanilla player | Works, with bossbar and particles |
| Mod on the client, but a Paper or vanilla server | The mod does nothing |
| Singleplayer / LAN | Same packets, no special case |

## 5. The challenges

Sizes: S = 0.5 day, M = 1.25 days, L = 3 days. Total: 27 S, 21 M, 13 L.

### Mod required (6)

| Challenge | Size | Today | On Fabric |
|---|---|---|---|
| WORLD_DECAY | L | Builds and uploads a resource pack, full reload each step | Server sends a list of hidden blocks, client redraws. No MWeb |
| LOW_VISION | L | Same, per player | Same, with one list per player |
| GHOST | L | Puts scaffolding into the real world | Only that player can walk through. World untouched |
| BLOCK_ASYNC | L | Resends fake blocks over and over | A real block view per player |
| LIMITED_SKILLS | M | Hides mobs on the server and guesses hits | Client does not draw them. Hits work normally |
| ROCKET | M | Unfinished, boost never starts | Hold jump to fly up, heat display, explodes when overheated |

Ghost, Block Async and Limited Skills work without a client mod on Paper. On Fabric they will need it.

### Mod optional (33)

| Challenge | Size | What gets better |
|---|---|---|
| ITEM_DECAY | M | Timer drawn as a bar, not rewritten item text |
| STACK_LIMIT | M | Changes the real stack size. Fixes villager trading |
| FLY | M | Gliding without swapping the chestplate |
| GRAVITY | L | Real gravity and smooth movement |
| IN_TIME | M | Timers above heads, only drawn nearby |
| CHECKPOINTS | M | Ghost figure, saves complete block data |
| TRON, SNAKE | M | Drawn trail, world blocks stay |
| REALISTIC | L | Smooth falling trees |
| CHUNK_RANDOMIZER | L | Real walls instead of particles |
| BORDER | M | Own wall per player |
| MINEFIELD_WORLD | L | Own mine look, faster world |
| RIGHT_TOOL | S | Wrong tool cannot start mining |
| STAY_AWAY, ANVIL_CRUSHER, BLOCK_WALL | S | Danger circle, shadow, wall preview |
| TRAFFIC_LIGHT, TICK_RATE, HIT_ORDER, FORCE_COLLECT, AREA_TIMER, MOB_HUNT, ITEM_HUNT, DEATH_HUNT, RUN_RANDOMIZER, HP_DRAIN, DAMAGER | S | Display with icons instead of a bossbar |
| VAMPIRE, COLLECT_BATTLE, NO_SAME_ITEM, RIVALS_COLLECT, PARTNER_ITEMS, MIRROR | M | Display, marked items in the inventory |

### Server only (22)

| Challenge | Size | What gets better |
|---|---|---|
| RANDOMIZER_BLOCK, RANDOMIZER_ENTITY | M | Covers every way something drops |
| RANDOMIZER_CHESTS, RANDOMIZER_DAMAGE | S | Direct hooks |
| RANDOMIZER_MOBS, MOB_BLOCKS | M | Replaces the mob before it spawns |
| CHUNK_FLATTENER, CHUNK_BLOCK_BREAK, CHUNK_DECAY, CHUNK_CLEARER | S | Less lag |
| CHUNK_SYNC | M | Also syncs chests |
| ONE_BIOME, RANDOMIZER_BIOMES, BLOCK_WORLD, MLG, DIM_SWAP | L | Proper temporary worlds |
| DAMAGE_MULTIPLIER | S | Multiplies before armor. Today armor counts twice |
| DISABLED | S | Blocks trading and crafting before the menu opens |
| NO_DOUBLE_KILL, DAMAGE_DUELL, BOOST_UP, SNEAK_SPAWN | S | Same rules |

### TODO, not planned yet

**RHYTHM_CRAFT** (roughly 10 days). Design notes are in `misc/rhythm/DESIGN.md`.

**REALISTIC** (L). Skipped in step 6, still Paper only.

**Addon challenges** (from other mods through the Challenge-API). Not on Fabric yet: the client part takes any name, the server part only knows our own list.

### Bugs in the Paper version that we should not copy

Found by reading the code, not by playing.

| Where | Problem |
|---|---|
| LOW_VISION, WORLD_DECAY | Look for a plugin called `MUtils-Web`, but the build says `MWeb`. If that is its name, they never start |
| `ResetCommand`, `build.gradle.kts` | Look for `MUtils-Timer` and `MTimer`. The Timer calls itself `Timer` |
| TICK_RATE | Ignores its settings. Uses a full CPU core while paused |
| TICK_RATE | Default of `timings.max` is `820*30`, above its own limit of `20*120` |
| IN_TIME | Player and mob times are swapped |
| CHUNK_CLEARER | Compares `from.y` with `to.x` |
| ONE_BIOME | The portal creates a world with the wrong name |
| GHOST | Puts scaffolding into the real world, so every player walks through it and it can stay after a crash |
| DISABLED, RANDOMIZER_CHESTS, BORDER, TRAFFIC_LIGHT, FORCE_COLLECT | Some listeners are active before the start |

## 6. Order of work

| # | Step | Days | Done when |
|---|---|---|---|
| 0 (done) | Try the risky parts: text library, one custom world, hidden blocks with and without Sodium, login | 5 | Each has a clear yes or no |
| 1 (done) | Move Paper, bring in MBridge and Challenge-API, create `common` | 5 | Paper works as before |
| 2 (done) | Session, events, commands, config, display, menu, login | 20 | One small challenge runs in singleplayer and on a server |
| 3 (done) | Packets, utility commands, World Decay, Low Vision | 10 | Tested with two modded players and one vanilla player |
| 4 (done) | S challenges | 13 | 29 finished (27 here, 2 from step 3). First beta |
| 5 (done) | M challenges | 26 | 50 finished |
| 5b (done)| Revise the client UI for challenges (menu, settings screen, HUD, based on `challenge/fabric/STYLE.md`), now that enough challenges exist to judge it | not estimated | Works well with all finished challenges |
| 6 (done) | Custom worlds and the other L challenges | 35 | All 61 finished (60, Realistic moved to TODO) |
| 7 (done) | Move the Timer in and build its Fabric version | 8–11 | Timer runs on Fabric |
| 8 | Release (first Fabric upload as beta) | – | Paper only gets fixes and game updates, then retires |

### Results of step 0

Tested on 26.3 in a real client, without Sodium and with Sodium 0.9.4-beta.2.

| Part | Works? | Notes |
|---|---|---|
| Text library | Yes | `adventure-platform-fabric` 7.2.0 and MC-Commons: chat, title, actionbar, bossbar |
| Custom world | Yes | Created, entered, left and deleted 3 times in singleplayer. One accessor mixin |
| Hidden blocks | Partly | Fine without Sodium. With Sodium, thick layers fail (see below) |
| Login | Yes | Mojang confirms a real account and rejects a fake one. Our API part: see "Results of step 2" |

**Vanilla and Sodium: what to watch out for.** Find the full solution when WORLD_DECAY and LOW_VISION are built.

| Topic | Vanilla | Sodium |
|---|---|---|
| Hide a block (wrap its model, draw nothing) | Works | Works |
| Faces next to a hidden block: set `cullFace(null)` | Works | Works |
| Those faces are black: use `minLightmap` and turn `ambientOcclusion` off | Works | Works |
| 42 solid layers, 96 blocks wide, all hidden | Blocks behind are drawn | **Only sky. Blocks behind are missing** |
| Cancel `VisGraph.setOpaque` with a mixin | Not needed | **No effect** |

- Likely reason: Sodium has its own check for which 16x16x16 sections are visible, and still counts hidden blocks as solid.
- Test with full solid sections. Small test areas pass even though the bug is there.
- The light fix makes faces fully sky-lit, so caves would be too bright. Needs something better.
- Not tested: fluids, chests and other block entities, shadows, shader mods.

### Results of step 2

Health Drainer runs in singleplayer and on a dedicated server. The API has to be built

| Part | State |
|---|---|
| Events | 29 kinds, 8 mixin classes. Each mixin has a game test |
| Challenges | `ctx.listen`, `ctx.task` and `ctx.display` pause and clean up by themselves |
| Login | Tested with a fake API: singleplayer, dedicated, cancelled, API down, Mojang says no, log out, restart |
| Menu, HUD, commands, teams | Done. Teams and settings are shared by all worlds in `config/MUtils/Challenges` |
| Packets | Hello message and session number. The rest: see "Results of step 3" |
| Finished jar | Starts on a real server, with the network library packed in |

Still open:
- **Display style** (`challenge/fabric/STYLE.md`): first version on Health Drainer. Sounds checked in step 8. Not checked: comfort settings.
- **Client UI for challenges** has to be revised once more challenges exist (step 5b).
- Metrics: done in step 8. Addon challenges: TODO (section 5). Player-head icons: done in step 5b.
- **Tested over LAN** with one client with and one without the mod (`runVanillaClient`): Health Drainer, boss bar, chat.
- A real Mojang login with the new `serverId` works. **Not tested:** two clients with the mod at once.
- Spanish and French have no texts for the new menu and login yet. They show the server's default language.

### Results of step 3

| Part | State |
|---|---|
| `playerState`, `globalState`, `event`, `request` | Done, tested with a real client: start, pause, respawn, stop, new start |
| Mod *required* | Done: start refused with names, kick with link, or spectator with `/challenge settings vanillaSpectators true` |
| Utility commands | Done, with tests. Backpack items and positions are saved per world, the backpack settings for all worlds |
| World Decay, Low Vision | Done, with and without Sodium. Game test with screenshots for both renderers |

**Hidden blocks** (`HiddenBlocks` in `fabric-core`). Replaces the "Vanilla and Sodium" notes of step 0.
- The renderer's copy of the world returns air for a hidden block: vanilla `RenderSectionRegion`, Sodium `LevelSlice`.
  So faces next to it are drawn, and Sodium's occlusion culling no longer counts it as solid. No model wrapping needed.
- Light is guessed as if the block was air: sky light falls down through hidden blocks until a visible one stops it,
  block light spreads one block. Dark caves stay dark.
- With Sodium, the full neighbor sections are copied while something is hidden (it normally copies 2 blocks), for the light guess.
- Water next to a visible block (waterlogged) disappears when water is hidden. Lava is never hidden.
- Still shown: block outline (decided), crack overlay, breaking particles, falling blocks and other entities.
- Not tested: shader mods, other Sodium versions (its mixins fail loudly), the light guess under a visible roof.

**World Decay**: first step right at the start, like Paper. Exactly `steps` steps hide every block, the ground only in the second half.
**Low Vision**: the choice screen opens on start and for late joiners. Exactly the set amount, final. Esc opens the pause menu,
the screen comes back after. Everything is hidden until the choice is confirmed. Blocks without an item (portals) can not be picked.

Good to know:
- Players who were made spectators get their old game mode back when the challenges stop, also after a restart.
- A request from the client is ignored while the challenge is paused.
- `/backpack` and `/position` work for everyone. The setup, resets and all other utility commands are for admins.
- Hidden players are gone from the tab list too, and become visible again after a restart.

Still open:
- **Not tested:** two clients with the mod at once, and an older mod version.
- **Addon challenges:** moved to the TODO list in section 5.

### Results of step 4

All 27 S challenges run on Fabric. Every one has a client game test (`challenge/<category>`), screenshots for each display and mark.
The first beta is not released yet.

| Part | State |
|---|---|
| Events | 7 new: picking up XP, inventory changes, mining progress, landing falling blocks, flowing fluids, chest loot, death messages. Each has a game test |
| Shared code | Own death messages (`ctx.kill`, `ctx.hurt`), hunts with `/itemhunt`, `/mobhunt`, `/deathhunt` (`skip`, `reset`) and progress saved with the world, item and mob pools |
| Display | Cues `GAIN` and `NEWS`, `tone` for displays without a countdown, a display per player (`updateEach`), the icon can change |
| World marks | `WorldMarks` in `fabric-core`: pixel art rings from a brush sprite, squares on the ground, outlines. Same with Sodium |
| Client parts | Stay Away (danger ring), Boost Up (ring of the range), Anvil Crusher (shadow below each anvil), Block Wall (marks on the ground of the next walls), Right Tool (no crack with a wrong tool), Tick Rate (the own player gets faster above 100% too) |
| HUD | Traffic Light draws a traffic light instead of the plate. Badges top left: Disabled (blocked actions), Damage Multiplier (`x2`). Hit Order shows the face of the player. Area Timer and Force Collect show an icon per biome group, height and world |

Paper bugs fixed on Fabric (the list in section 5 and the old "to discuss" list):
- Boost Up "Only Mobs" boosts only living entities. Stay Away checks the nearest mob. Damager has one timer. Mob Hunt keeps the hunt when paused.
- Item Hunt checks every inventory change. No Double Kill starts without a previous kill.
- Chunk Block Break drops the real items of every block, split into full stacks. Chunk Clearer compares the right axes.
- Force Collect and Traffic Light swap min and max. Tick Rate uses its settings, the default of `timings.max` is now `20*30` (also on Paper).
- Run Randomizer gives 64 items in both modes. Area Timer `global` and Hit Order `visual` work.

Decided while building:
- Damage Duell does not hurt the attacker, like its description says. Paper hurts the attacker too.
- Right Tool gives a wooden axe with half durability. Paper meant that too, but gave a full one.
- Tick Rate goes back to normal speed while paused.
- Random items (Run Randomizer, Randomizer Chests, Item Hunt, Force Collect) only come from items you can get in survival.
- Disabled crafting only blocks the crafting table, like Paper. The 2x2 grid in the inventory still works.
- Anvil Crusher: damage by anvils does not speed it up, a player is safe for 5 seconds after respawning.
- Boost Up works every tick, also when the player stands still. Only players in survival or adventure boost.
- Tick Rate: `ticks` is the range of ticks per second (default 3 to 60), `timings` are seconds (default 8 to 30). Paper ignores both.

Still open:
- **Not tested:** two clients with the mod at once, players without the mod (`runVanillaClient`). The cues sound good (checked in step 8).
- Spanish and French have no texts for the new messages yet.

### Results of step 5

All 21 M challenges run on Fabric, 50 in total. Every one has a client game test, also with Sodium for the drawn ones.

| Part | State |
|---|---|
| Events | 7 new: gliding, stack limit, floating (flying kick), block drops, entity loot table, effects, chunk loads. Each has a game test |
| Shared code | `ItemData` (own data on items under `mchallenge.<key>`), `Trails` (tiles per block, drawn by the mod, fake blocks for players without it) |
| Client marks | `ItemMarks` in `fabric-core`: bar or outline on items in the inventory. `EntityMarks`: label above an entity or hide it |
| Mod required | Limited Skills: role screen on start, hidden mobs for the damage role. Rocket: hold jump, the server checks the heat |
| Mod optional | Item Decay (bar on the item), In Time (label above every entity, also items), Tron and Snake (drawn trail), collect challenges (marked items), Stack Limit, Fly |
| Server only | Randomizer Block, Entity, Mobs, Mob Blocks, Chunk Sync (also chests, per world), Checkpoints (ghost figure on F) |

Paper bugs fixed on Fabric:
- In Time: player and mob times were swapped. Border: the setting was used as diameter, only the player who grew it saw the new size.
- No Same Item: stopped after the first player, health was never updated. Rivals Collect crashed without a mode.
- Collect Battle: tasks piled up each round, the bar was wrong, air could be chosen. Limited Skills: arrows still hurt mobs.
- Checkpoints: going back did not stop, swapped chests and barrels. Chunk Sync mixed up worlds. Tron only killed on the own trail.

Decided while building:
- Rocket: hold jump to fly up, heat goes up while flying, at full heat the player explodes (no block damage).
- In Time and Vampire start again with the start value after a death. In Time counts every entity, also items (they do not merge).
- Tron: every trail kills, also the own one. Snake places real blocks, they can not be broken.
- Mirror: all settings are off by default, like Paper.
- Running challenges end when the server stops, so Border, Chunk Sync and Checkpoints save nothing.
- `InventoryChangeEvent.item` is a copy. Changing the inventory in that event does not reach the client, do it in the next tick.

Still open:
- **Not tested:** two clients with the mod at once, players without the mod (`runVanillaClient`). The cues sound good (checked in step 8).
- Spanish and French have no texts for the new messages yet.

### Decisions for step 5b

Chosen from mockups: cards (A) in the look of the game's screens. A compact list (B) may come later as a switch.

| Topic | Decision |
|---|---|
| Layout | Top: search, Start/Stop, Pause/Resume, icons of the active challenges (click jumps to them). Left: Favorites, History, Premium (only without premium, opens the shop), tags. Right: categories with cards, scrollbar |
| Look | The game's sprites, see "Menus and screens" in `STYLE.md`. Drawn through a theme, so another look only swaps sprites |
| Card | Icon in a slot, name, tags and description in half size text. Left click turns on and off, right click opens the settings. On: white outline and a check |
| Locked (premium) | Gold overlay, padlock in the middle, chains from all four corners up to it (sprites in `sprites/menu/`). Tooltip says why, click opens the shop. Moved from its category to "Locked" at the bottom |
| Categories | New field in `Challenges`, collapsible. Chunky, Randomizer, World, Hunts & Goals, Health & Damage, Movement, Rules, Multiplayer. "Featured" at the top holds everything marked as `new` in `data/challenges.json` on GitHub, also locked ones |
| Filters | Favorites and History combine with the tags. Tags are single choice, with "All" |
| Start / Stop | Start becomes Stop while running, Stop asks first. Pause becomes Resume, grey while stopped |
| Saved state | Search, filters, collapsed categories, scroll position and the open settings screen, in memory, one per world or server |
| Settings screen | Redone in the same step and look |

| Category | Challenges |
|---|---|
| Chunky | Chunk Flattener, Chunk Block Break, Chunk Decay, Chunk Clearer, Chunk Sync, Chunk Randomizer |
| Randomizer | Randomizer Block, Entity, Biomes, Mobs, Damage, Chests, Mob Blocks, Run Randomizer, Sneak Spawn |
| World | World Decay, Low Vision, Block World, Minefield World, One Biome, Dim Swap, Border, Block Wall, Realistic |
| Hunts & Goals | Mob Hunt, Item Hunt, Death Hunt, Force Collect |
| Health & Damage | HP Drain, Damage Multiplier, Damager, Vampire, Anvil Crusher, Stay Away, No Double Kill, In Time, MLG |
| Movement | Fly, Gravity, Boost Up, Rocket, Traffic Light, Snake, Ghost, Checkpoints |
| Rules | Disabled, Right Tool, Stack Limit, Item Decay, Area Timer, Tick Rate |
| Multiplayer | Block Async, Collect Battle, Damage Duell, Hit Order, Limited Skills, Mirror, No Same Item, Partner Items, Rivals Collect, Tron |

**State of step 5b.** Menu, settings screen and HUD are done.
- Screens in `client/menu/`: `ChallengeScreen`, `SettingsScreen`, `CardGrid` (groups and scrolling), widgets in `MenuWidgets.kt`.
  Every sprite and color comes from `MenuThemes.current` in `MenuTheme.kt`, own sprites are in `sprites/menu/`.
- Settings: Back returns to the list, Esc closes the menu and the settings open again next time.
- Player heads in the menu now show their texture (`iconOf`).
- Game test: screenshots at GUI scale 4, 3 and 2 in 1080p, locked cards, saved state, Stop asks first.
- Rhythm Craft is in Rules for now. The shop button opens `https://mutils.net/premium`.

### Results of step 6

All L challenges except Realistic run on Fabric, 60 in total. Each has a client game test, the drawn ones also with Sodium.

| Part | State |
|---|---|
| Temporary worlds | `TempWorlds` in `fabric-core` (`scope.worlds`): own levels with seed, biome source and a `WorldShaper` for terrain and decoration. Portals and respawns can be linked to a set of them. Deleted on stop, leftovers on the next start |
| World challenges | `ChallengeWorlds` (`session.worlds`): Block World, Minefield World, One Biome and Randomizer Biomes add a `WorldRule` in `start()`, all share one set of overworld, nether and end |
| Per player blocks | `PassableBlocks` in `fabric-core`: blocks one player walks through and cannot aim at, the same rule on server and client. `HiddenBlocks` hides single positions too, `GhostBlocks` draws blocks see-through |
| Client marks | `WorldMarks.Wall`: upright walls around an area |
| Events | `PortalEvent`, the target of a nether or end portal can be changed |
| Mod required | Ghost, Block Async |
| Mod optional | Gravity (display), Chunk Randomizer (walls), One Biome and MLG (display) |
| Server only | Block World, Minefield World, Randomizer Biomes, Dim Swap |

Paper bugs fixed on Fabric:
- One Biome: the portal world had the wrong name. Now the portals of all world challenges lead into the matching temporary world.
- Ghost changed the real world for everyone. Now only the ghost walks through, the world stays untouched.
- Gravity used potion effects. Now it changes the real gravity, also on the client.

Decided while building:
- Temporary worlds always use the normal generation of vanilla with a random seed, also when the main world is flat.
- After stop, players return to where they were before the start. Offline players land at the world spawn when they join.
- One Biome builds the next set of worlds 10 seconds before the swap, so the swap does not lag. The void biome is left out here and in Randomizer Biomes.
- Block World uses only full blocks without gravity. Minefield places no mines within one chunk of the spawn and keeps the gold pressure plate. The Paper side effect that reset the respawn point is gone.
- MLG: own flat world per round, announced 3 seconds before. Landing means 10 ticks on the floor. Who would die comes back first and dies at home.
- Dim Swap: start in the nether (the arrival portal is removed). Nether portals lead to the outer end at (0, 1130), on an obsidian platform if there is no land. The end has no dragon, its exit portal is open from the start and leads to the overworld spawn. There the end pillars with crystals and the podium are built, and the dragon appears with the first player. A display shows its health. After stop the end fight is set back.
- Chunk Randomizer: a locked chunk is a world border that only this player gets. No instant effects. Fluids, bedrock and portals stay.
- Gravity: players and mobs within 96 blocks. Items and projectiles keep the normal gravity, changing it on the server only would make them stutter on the client. No gravity: sneak to sink. Anti gravity hurts above the build limit + 32.
- Ghost: the ghost cannot aim at its blocks, so it can mine what is behind them. Inside them it freezes, with glide it sinks slowly.
- Block Async: the broken block stays real on the server, the breaker gets the drops and no longer sees or touches it. Breaking, hitting or using a block that someone else broke kills, and everyone sees a red outline there. On stop and with `/blockasync show-all` all broken blocks are removed for everyone. Paper also moved the respawn point there, that is dropped.

Still open:
- **Not tested:** Ghost and Block Async with two modded clients, the view of the other player. Block Async was never played, only the game test runs.
- Block Async: block entities and placing, fixed in step 8.
- Area Timer in world mode shows the name of the temporary world (`temp/challenge_1_overworld`). Decided: fine as it is.
- Spanish and French have no texts for the new gravity names.

## 7. Moving the Timer in

| | Today | In one repo |
|---|---|---|
| Repos touched by a shared change | Up to 4 | 1 |
| Minecraft update | Done twice. Timer is on 26.1.2, MChallenge on 26.3 | Done once |
| Versions | MChallenge uses Timer-API 1.1.3, the source is 1.2.0 | Always match |
| Timer ↔ challenge link | Finds plugins by name, with wrong names | Checked by the compiler |

- **Cost:** 2–3 days to move, 6–8 days for the Fabric version.
- **Saves:** about 1 day per Minecraft update, and about 5 days by not building a second Fabric base.
- **Decided:** yes, as step 7, so it does not delay the challenges. Keep two separate downloads.
- **Licenses:** decided AGPL-3 for everything, also Timer and Timer-API.
- The git move was done with `git subtree`, so the history is kept.

### Results of step 7

Timer and Timer-API live in this repo (`timer/`, `libs/timer-api`), Paper and Fabric are two separate downloads like before (`MTimer`, `MTimer-Fabric`). Server and client game tests cover ticking, countdown end, rules, goals, personal timers, the save, the sync with challenges, the plate, the menu and the editor.

| Part | State |
|---|---|
| Modules | `timer/common` (designs, rules, goals, `TimerFormat`, `TimerStyle`), `timer/paper`, `timer/fabric`. Texts in `data/language/mtimer`, synced to the translation repo |
| Shared UI | Theme, widgets, card grid, setting cards and the menu settings screen moved from MChallenge to `fabric-core` (`client/ui`). Their sprites are packed once under the `mutils` namespace. The chosen theme and compact mode count for both mods (`config/MUtils/menu.json`) |
| Sync | Always on when both are installed, the setting is gone. Fabric: two events in `fabric-core` (`ChallengeStatusEvent`, `TimerStatusEvent`), no plugin lookups. Paper: the Timer plugin is now called `Timer`, MChallenge loads it with `OMIT` so the load order has no cycle |
| Storage | Time, direction, look and visibility of the global and all personal timers are saved with the world (`mtimer:timers`). Designs, rules, goals and settings are global in `config/MUtils/Timer`. A world never opens with a running timer |
| Display | Players with the mod: the timer stands on a plate above the hotbar, counts on by itself and only gets changes from the server. Action bar messages move up above it. A countdown flashes and ticks in its last 10 seconds. Players without it: action bar or boss bar, like on Paper |
| Menu | `/timer` (admins, global and personal tab) and `/ptimer` (everyone, personal) open a menu in the look of the challenge menu. Players without the mod get the commands in chat |
| Design editor | Simple mode: format (4 choices with an example), milliseconds, colors from a palette or hex (several make a gradient), animation, bold, italic, text before and after, the same for the paused look (or copy the running look, or a grey one in one click). Advanced mode edits the raw MiniMessage like on Paper. Both save the old format, so old designs work. Presets and designs of others are copied, not changed |

Paper bugs fixed on Fabric:
- Deleting a design deleted the file in the wrong folder, so the design came back after a restart.
- A countdown went below 0 and showed negative times. Now it stops exactly at 0, and times can not be set below 0.
- Starting the timer turned the daylight cycle and the AI of all mobs on, also with Freeze World off. Now Freeze World uses the tick freeze of the game and only undoes a freeze it made itself.
- Spectator on death switched the immediate respawn gamerule for everyone, which raced with several deaths. Now the player respawns normally and is moved back to the place of death as a spectator.
- The global timer never showed the boss bar, the boss bar needed a player.
- The design of a timer was found by comparing the whole design, two equal designs got mixed up. Now the id is stored.
- A changed Freeze World rule only worked after the next start or pause.
- Messages were sent in one language for everyone, now each player gets their own.
- Milliseconds with two digits were padded to 2 instead of 3 (`5` became `05`, read as 50 ms).
- The tick task of a removed timer still ran once more.
- Animated gradients with 3 or more colors jumped: MiniMessage reverses the colors for a negative phase. Now the colors are moved in whole steps and MiniMessage only gets a positive rest. Lives in `common`, so Paper is fixed too.

Decided while building:
- Freeze World blocks building, using and fighting for players in survival and adventure, and moving for non admins. Hunger stands still too.
- Personal timers only count while their player is online and pause when the player leaves.
- The plate shows the global timer while it runs, else the own personal timer if visible, else the paused global one.
- Death rules (punishment, spectator, death goal) only count while the global timer runs, like on Paper.

Still open:
- **Not tested:** a dedicated server with players without the mod (action bar and boss bar look), and Paper after the rename to `Timer` together with MChallenge.
- The design workshop of Paper (public designs from the web) has no Fabric version yet.
- Spanish and French have no texts for the Fabric menu and editor, they show English.
- The time field needs Enter, there is no hint when an input is wrong besides the red text.

### Step 8: before the release

| Part | State |
|---|---|
| Login API | Live. A real Mojang login works |
| `mutils_fabric_core` | Own version `coreVersion` in `gradle.properties`, MChallenge and MTimer both bundle it and need `>=coreVersion`. Bump it on every change of `fabric-core`, else Fabric may load an older copy with the same number |
| Mod metadata | Description, author and links (mutils.net, GitHub) in all three `fabric.mod.json` |
| Modrinth | Version numbers get the loader: `140-paper`, `140-fabric`. Fabric uploads use `fabricPublishState` (beta). Not published yet |
| Metrics | `Metrics` and `ChallengeMetrics` moved to `challenge/common`, Paper and Fabric fill a `ChallengeMetrics.Source`. Fabric reports from every logical server (dedicated, singleplayer, LAN) with platform `fabric`, same endpoint and opt-out as Paper. Dev runs and game tests send nothing |
| Block Async | Placing into an own broken block replaces the real block (`PassableBlocks` with `replaceable`). Everyone else keeps seeing and touching the old block (`FakeBlocks` on both sides, `HiddenBlocks.setReplaced` for the look). Block entities of hidden blocks are not drawn, vanilla and Sodium only ask for them when the state they get has one. Game test with a chest and a simulated second player, vanilla and Sodium |

Still open:
- Changelogs (`changelog`, `timerChangelog`) for the first Fabric upload, README and Modrinth page with a Fabric part.
- Spanish and French: MChallenge misses 330 keys (`fabric.help`, `fabric.menu`, `fabric.login`, …), MTimer 133 (`fabric.editor`, `fabric.menu`).
- **Not tested:** two clients with the mod at once (Block Async, Ghost). Two dev clients over LAN would work: `runFabricClient` twice, `challenge/dev` lets LAN accept clients without an account.
- Block Async: when the old block was a chest, the others see no chest there after the placing (its look comes from the block entity, which is gone). Its items drop when the placer replaces it.

## 8. One code base for Paper and Fabric, using Silk?

I looked again, this time at the open pull requests. The one I found for Paper is **#97 "Fix silk-paper"**. It has
243 new lines and is not merged. If you meant a different one, tell me.

| | Main branch | With #97 |
|---|---|---|
| Minecraft version for Paper | 1.21.1, switched off | 26.3, switched on |
| Commands on Paper | No | **Yes** |
| Chest menus on Paper | No | **Yes** |
| Saved data on Paper | No | **Yes** |
| Test mod runs on Paper | No | **Yes** |
| Events on Paper | Join, quit, login, server start/stop, damage | The same |
| Packets on Paper | Not connected | The same |

- **#99** builds on #97. It only checks which events are missing on Paper.
- **#74** adds death, spawn, chat and interact events for both. It is from June 2025 and not merged.

So #97 solves commands and menus. The biggest part is still missing: we need 56 kinds of events, and Silk would
offer about 8 even with #74.

| Extra days compared with Fabric only | A: separate | B: share all 61 | C: share only new server challenges |
|---|---|---|---|
| Update silk-paper | 0 | 0 (#97) | 0 (#97) |
| Connect events on Paper | 0 | 9–11 | 3–4 |
| Menus, commands, tasks | 0 | 1–2 | 1–2 |
| Test again on Paper | 0 | ~15 | 0 |
| **Total** | **0** | **25–28 (+22–25%)** | **4–6** |
| Before #97 I had estimated | 0 | 32–39 | 7–11 |
| Pays off after this many new challenges on both | – | 50–56 | 8–12 |

Also, the 6 *required* challenges and all client displays can never be shared with Paper.

**Recommendation: A, without Silk.** If Paper is retired, B and C have nothing to pay off. If you later keep Paper
after all, choose C, and #97 makes that clearly cheaper than I first thought. A does not block it.

## 9. Risks

| Risk | Answer |
|---|---|
| Hidden blocks may clash with Sodium | Solved in step 3, see "Hidden blocks" there |
| Text library (Adventure) on 26.3 | Paper's docs name `adventure-platform-mod-shared` 7.2.0. Tested in step 0 |
| Custom worlds behave oddly | One test world in step 0: create, enter, leave, delete |
| Login depends on the API update | Build the mod side against a test server first |
| Game updates break mixins | Keep them few and in one place |

## 10. How we test

- **Step 1:** build Paper, start the server with an old config, start/pause/stop 5 challenges, run `craftReadme`.
- **Each challenge:** singleplayer, LAN and dedicated server. Start, pause, resume, stop, rejoin, die, change dimension.
- **Compare:** a list of Paper vs Fabric. A challenge is done when every Paper setting works.
- **Packets:** two modded players, one vanilla player, one with an older mod version.
- **Login:** valid account, offline account, expired token, API switched off.
- **Automatic:** Fabric game tests for start/stop, packets and each mixin. The repo has no tests today.

## First files to touch

- `settings.gradle.kts`, `build.gradle.kts`, new `buildSrc/`
- `Challenges.kt`, `StatusChanger.kt`, `ChallengeManager.kt`, `TeamManager.kt`
- `utils/config/*`, `loader/MChallengeBootstrap.java`
- `MUtilsBridge.kt` (from MBridge)
- `CLAUDE.md` after step 1

Sources: [Adventure for mods](https://docs.papermc.io/adventure/platform/modded/),
[Silk #97](https://github.com/SilkMC/silk/pull/97), [#99](https://github.com/SilkMC/silk/pull/99),
[#74](https://github.com/SilkMC/silk/pull/74)
