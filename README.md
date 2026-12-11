<p align="center">
  <img src=".github/hunterbuddy-banner.png" alt="HunterBuddy, Meteor addon for 2b2t">
</p>

# HunterBuddy

> **Every line in this repository was written by us, or comes from open-source projects whose licenses we actually read. If you came here looking for your code: it isn't here. Take your time though, reading it is free. That's how open source works.**

A Meteor Client addon for hunting, flight, visuals, inventory logistics, and utility tools.

Created by **Texy** and **DragonFood**, for their own 2b2t hunting. Texy started it to get off FutureClient and
RusherHack and build everything on Meteor instead — that mostly worked out; the only piece of either one still
around is code that ended up ported into this addon rather than run from its original client (RusherHack's elytra
flight shape in `elytra-auto-fly`, Future's totem swap in `f-totem`). Bits of Jeff mod's code went in where they
were useful; modules that started from other addons were later rewritten from written specifications. Have
fun with it, and open a GitHub issue if you hit a problem.

Support, updates and the community are on Discord: [discord.gg/v5B78esCEu](https://discord.gg/v5B78esCEu)

<p align="center">
  <a href="https://discord.gg/v5B78esCEu"><img src=".github/hunterbuddy-discord.png" alt="Join the HunterBuddy Discord"></a>
</p>

Target: **Minecraft 1.21.11 only** (Yarn `1.21.11+build.3`, Fabric Loader `0.18.2`, Meteor `1.21.11-SNAPSHOT`).

## Before you start

Meteor starts every module off. HunterBuddy does not turn anything on for you. Set these up first, especially if you want to run HunterBot.

1. **Baritone with elytra support.** The bot drives its flight through Baritone. It was developed against this project's own Baritone build, [HunterBuddy Baritone](https://github.com/Likon69/hunterbuddy-baritone). A stock public Baritone has not been tested yet. `firework-delay` also writes two Baritone settings that only exist in that build.
2. **Xaero's World Map, Minimap and XaeroPlus.** HunterBot reads the old chunk and new chunk data of XaeroPlus's `OldChunks` and `PaletteNewChunks` modules. It also publishes waypoints and restores the position of the Xaero world map. Several other modules use Xaero waypoints too, for example `waypoint-follower`, `highway-taxi` and `chunk-radar`.
3. **Turn on the support modules yourself.**
   - `h-mine`: HunterBot refuses to start while it is off. It also needs `mode` on PACKET and `rotate` off, which are the defaults.
   - `auto-eat-sync`, `kill-aura-plus` and `auto-log-plus`: HunterBot does not refuse to start without them. At start it writes a `PREFLIGHT` line to the log with `support.autoEat`, `support.killAura` and `support.autoLog` set to on or off, and it tells you in the chat when one of them is off.
4. **Bind a key for the bot map yourself.** The setting is `hunter-open-map` in the TreeJava module and it has no default key. Without it you cannot open the map.
5. **Start in the Nether, on a trail.** At start the bot tells you in the chat what is missing: supplies under their minimum, a support module that is off, `not in the Nether`, or `no trail in view: place me on a trail`.
6. **Keep conflicting modules off.** HunterBot refuses to start while any of these is on: `SpawnerDetector`, `waypoint-follower`, `TrailFollower`, `arealoader`, `RocketFly`, `Pitch40`, `pitch40-classic`, `ElytraRecast`, `ElytraBounce`, `elytra-keeper`, `auto-portal`, `grim-scaffold`, `grim-air-place`, `pearl-butler`, `shulker-sorter`, `Villager Trading`, `Experience Trader Starter` and Meteor's own ElytraFly.

## HunterBot (TreeJava)

HunterBot follows old chunk trails by itself. You turn on the `TreeJava` module (Hunt category) and it starts the bot selected in its `bot` setting, which is `hunterbot` by default. It has been run on 2b2t only. It is work in progress. Read the known limits below before you leave it alone.

<details>
<summary><b>How it works</b></summary>

- **Autopilot** is on by default (`hunter-autopilot`). With it off the bot only watches and does not fly.
- **Trails.** It reads the chunks that load around you and marks old ones using XaeroPlus. `hunter-trail-kind` picks which trails to follow: both kinds, only old 1.12 trails, or only modern stored trails. It flies along the trail with Baritone's elytra flight and keeps a map of what it has seen.
- **Branches.** You can select a branch on the map and tell the bot to follow it. It can also visit new exits of the trail it is on (`exits-at-once`).
- **Signals.** It groups clues it sees along the trail, such as lava flows (`lava-flow-counted`), to judge where players stopped.
- **Crossings.** When it judges a player stop, it can cross to the other dimension through a seen portal or build its own nether portal. A portal takes fourteen obsidian and `hunter-portal-obsidian-reserve` keeps a spare on top of that. Portals that are active near the start point are treated as yours and never used (`hunter-user-portal-start-radius`). If nothing is on the other side, it comes back.
- **Lava and falls.** It has routines for flying low over lava, falling into lava and catching a fall.
- **Regear.** When rockets, elytras, enchanted golden apples, totems or obsidian fall under the `hunter-regear-*` minimums, it stops to refill from supply shulker boxes. The amounts, delays and time limits are all settings in the TreeJava module.
- **Gates.** The bot waits while `auto-eat-sync` is eating, while `AutoFlyingRegear` is running or has a regear pending, and, when it is not gliding, while there is a combat target.
- **Finds.** When enough storage or building evidence builds up around a spot (`hunter-found-*` settings), it calls it a stash or a base and ends the run.
- **Ending a run.** A run ends on a find, when supplies run out, when the budget is spent, or when it cannot return. The budget is 1000 km or 12 real hours by default (`hunter-budget-km`, `hunter-budget-hours`). Then `hunter-end-action` decides what happens. The default is DISCONNECT. The other choice is STOP, which stays connected.
- **After a disconnect.** `hunter-resume-after-disconnect` is off by default. When on, it resumes only after a disconnect of at most `hunter-resume-max-offline-minutes` (15 by default) and at most `hunter-resume-max-per-hour` times (2 by default).
- **Alerts.** `hunter-alert-webhook` sends alerts to a Discord webhook if you set one. Positions are hidden in them.
- **Waypoints and chat.** `hunter-waypoints` publishes confirmed trail nodes as Xaero waypoints. `hunter-announcements` announces trail nodes and changed decisions in the chat.
- **Files.** The map and run state are kept per server under `hunterbuddy/` in the Meteor folder. Trace logs go to `hunterbuddy/bt`.
- **Coordinates.** `censor-coords` is on by default and hides coordinates in the TreeJava HUD and in chat messages. Log files keep them.

</details>

<details>
<summary><b>The map and its orders</b></summary>

The map is a screen of its own. Open it with the key you set in `hunter-open-map`. It opens even while the module is off. Drag to move it, scroll to zoom. `hunter-map-scale` makes the whole screen bigger, from 1 to 3.

- **Mouse.** Click to select a trail or a marker. Ctrl+click adds or removes a branch. Right-drag selects the branches in an area. Esc ends placement, closes a menu, clears the selection, then closes the map.
- **Layers.** The layers menu has portals (grouped), interest points, junctions, frontiers and the flown route history. Old and modern trails have their own colors.
- **Bot buttons.** Start / Stop, Pause / Resume, Land & Stop and Cancel order.
- **Follow selection** and **Cross and follow selection** fly the selected branches. The crossing one asks for a second click.
- **On a selected cell.** Fly here, Cross here and look (second click to confirm) and Copy coordinates.
- **On a selected exit.** Follow from this exit and Forget this point.
- **Look points.** Add a look point, then click the band to place numbered points.
- **Map data.** Forget visible and Forget explored, both with a confirm click. The map of the other dimension is read only.
- **Orders while the bot is off.** Fly here, selection orders and Cross here and look wait in a queue and start when the bot is turned on. Land & Stop is refused when the bot is off. Selection orders and Cross here and look survive a restart.
- **Minimap.** `HunterMinimap` is a HUD element. `hunter-map-zoom-in` and `hunter-map-zoom-out` are keybinds for it.

</details>

<details>
<summary><b>HunterBot settings that matter most</b></summary>

All of them are in the TreeJava module. Many tuning settings only show when `hunter-show-advanced` is on.

| Setting | Default | What it does |
|---|---|---|
| `bot` | `hunterbot` | Which bot starts when TreeJava is activated. |
| `hunter-autopilot` | on | Follow old trails with the flight system. Changing it restarts HunterBot. |
| `hunter-budget-km` | 1000 | Kilometres flown in one run before it lands and stops. |
| `hunter-budget-hours` | 12 | Real hours in one run before it lands and stops. |
| `hunter-end-action` | DISCONNECT | What to do after a run ends with a reason: disconnect or stay connected. |
| `hunter-resume-after-disconnect` | off | Resume the run after a disconnect, within the resume limits. |
| `hunter-trail-kind` | BOTH | Both kinds, only old 1.12 trails, or only modern stored trails. |
| `hunter-open-map` | none | Key that opens the map. |
| `hunter-map-scale` | 1 | Size of the map screen, 1 to 3. |
| `hunter-waypoints` | on | Publish confirmed trail nodes as Xaero waypoints. |
| `hunter-announcements` | on | Announce new trail nodes and changed decisions in chat. |
| `exits-at-once` | off | Visit each new open exit once as soon as it appears. |
| `lava-flow-counted` | on | Count lava flows as signals. The map has a button for the same option. |
| `seen-portals-checked` | on | Check seen portals as crossing candidates. The map has a button for the same option. |
| `hunter-alert-webhook` | empty | Discord webhook for HunterBot alerts. |
| `censor-coords` | on | Hide coordinates in the HUD and chat. |
| `rocket-reserve` | 1 | Minimum rockets the consumable policy keeps. |
| `hunter-regear-*` | see module | Minimums and goals for rockets, elytras, golden apples, totems, obsidian and ender chests, plus refill timing. |

</details>

<details>
<summary><b>Known limits</b></summary>

- It is work in progress. Multi-day unattended runs are a goal. They are not something that has been shown to work yet.
- It can land or turn back at the wrong place.
- It has only been run on 2b2t.
- It needs a Baritone build with elytra support. It was developed against the project's own build. A stock public Baritone has not been tested.
- It refuses to start while `h-mine` is off or while one of the conflicting modules is on (see Before you start).
- A run ends by disconnecting by default.
- Many settings are for tuning and diagnostics. Do not change them without a reason.
- TreeJava can also run a second bot, FarmerBuddy. It is not covered here.

</details>

## Categories and modules

<details>
<summary><b>Modules</b></summary>

Only modules registered by `HunterBuddyAddon` are listed below. Source files that are present but deliberately not registered are not documented as available modules.

### Hunt (18)

Stash hunting, trail and waypoint travel, elytra flight, and world reconnaissance.

| Meteor name | Description |
|---|---|
| `arealoader` | Loads chunks by flying a rectangle, spiral, zigzag or circle route, with Pitch40 or RocketFly in the Overworld (`overworld-flight-mode`) and Baritone's elytra pathing in the Nether. Routes can be saved and resumed, and `disconnect-on-completion` logs you out at the end. |
| `auto-portal` | Builds a nether portal frame with obsidian, lights it, and highlights it as it goes up. With `baritone-path-to-portal` it then walks you into the portal. |
| `chunk-radar` | Follows the 1.12 trail from the blocks in each arriving chunk, fits a line through the hits, and tells you when the trail is acquired, lost, turning or a stash. Remembers trails between sessions, marks them on Xaero, and can alert Discord. |
| `elytra-auto-fly` | Elytra flight cycle: Pitch40 climb up to `max-altitude`, then a manual-pitch descent (`descend-pitch`) with optional auto fireworks until `min-altitude`, looped. |
| `ElytraBounce` | Bounce-style elytra travel with speed and rotation locks, a highway obstacle passer and portal-trap avoidance. `solve-pitch` picks the fastest bounce angle for the ceiling above you. `chestplate-fakefly` keeps a chest piece worn and swaps the elytra in only for take-off. `stop-near-entities` turns it off when a warden, TNT minecart or primed TNT is ahead on the highway (`hazard-range`, `hazard-width`, `hazard-height`), against highway traps. |
| `ElytraRecast` | Flight recovery fallback: when you stop flying or drop below `min-altitude`, it jumps, reopens the elytra and climbs back with rockets. It can switch itself off when you run out of rockets. |
| `heading-lock` | Holds your yaw on the nearest multiple of 45 degrees. `2b2t-bypass` adds a tiny random wobble so the yaw is never perfectly constant. |
| `old-chunk-notifier` | Detects 1.12 and/or 1.19+ old chunks (`chunk-type`) in chosen dimensions and sends a Discord webhook, an Xaero marker, or both. Only groups of at least `min-cluster-size` adjacent chunks count, and it can ping you. |
| `Pitch40` | Pitch40 helper: syncs bounds with Meteor's ElytraFly and turns Pitch40 back on after a reconnect. `chest-swap` glides with a chest piece worn and swaps the elytra in only when needed. |
| `pitch40-classic` | Standalone elytra pitch oscillation: it climbs until `upper-bound` (220 by default), then glides down until `lower-bound` (120 by default), using CLASSIC +40/-40 or EFFICIENT angles and its own auto-firework. It does not use Meteor's ElytraFly. |
| `RocketFly` | Keeps level flight with fireworks used every `timed-delay` ms, at a fixed Y level. It can climb over terrain ahead (`obstacle-lookahead`) and take off from the ground. |
| `stash-finder` | Finds player stashes by counting containers, signs, item frames, stasis pearls and more per chunk, with per-type minimums and filters for generated structures. Alerts by chat, tracer, Xaero waypoint or Discord, and can hide coordinates. |
| `TrailFollower` | Follows detected trails in all dimensions. `heading-turn-limit` limits turning, `ignore-behind` drops chunks far behind you, and `lost-trail-scan` (weave, spin or hold) searches when the trail runs out. |
| `visual-range-notifier` | Alerts when players enter or leave visual range, when chosen items lie on the ground, and on nearby end crystal or respawn anchor activity. Sends to chat, sound or Discord, which can also report your death and disconnects. Tracked items (`tracked-items`) also get a beam and a marker cube (`item-beam`, on by default; `beam-color`, `beam-height`, `through-walls`), and `beam-labels` names the five closest ones more than 16 blocks away with their count and distance. |
| `waypoint-follower` | Follows Xaero waypoints whose name starts with `waypoint-prefix` (`Hunt_` by default), in order or closest first, with a flight mode per dimension: RocketFly, Pitch40, Baritone elytra or None (manual) in the Overworld (`overworld-flight-mode`) and the End (`end-flight-mode`), and Baritone or None in the Nether (`nether-flight-mode`). With `land-on-arrival` (on by default) it lands at the last waypoint with Baritone's safe landing instead of gliding on, and gives up after `landing-timeout` seconds. `manual-override` (on by default) hands control back while you move the mouse or hold a movement key and takes it again after `manual-override-delay` seconds without input. `waypoint-label` draws the distance and time left above the current waypoint, with the same for the last waypoint on a second line (`label-final-destination`). At the end it stops, switches off or leaves the server. `seed-route` can lay the waypoints along a mapped trail for you. |
| `highway-taxi` | Travels along Nether highways to your Xaero temporary waypoints, oldest first, and removes each one on arrival. Place a temporary waypoint on the Xaero map, then enable it. `render-path-on-map` draws the path on the Xaero maps and needs XaeroPlus. |
| `trident-fly` | **Experimental.** Flies with a Riptide trident in open air, using a temporary block and a water bucket under the player. It needs a Riptide trident and a water bucket in the hotbar. With `baritone-boost` Baritone steers its elytra path while this module supplies the thrust instead of fireworks. With `debug-log` it records flight measurements. |
| `TreeJava` | Runs the HunterBot or FarmerBuddy behavior trees. See the HunterBot section above. |

### Visuals (14)

ESP, overlays, and render helpers.

| Meteor name | Description |
|---|---|
| `cave-air` | Highlights portal-shaped holes of air inside cave air, a sign of a broken nether portal, with a beacon line and an optional sound. Scans per dimension between `min-y` and `max-y`; `strict-portal-shape` and the max portal size tune false positives. |
| `drone-camera` | Films you from outside while you glide and through a whole SpawnerDetector run: it picks its own shots, follows you down the hole, around the room and back out, and never sticks to your back. Only changes what is drawn. |
| `entity-view` | Rescales mobs and players, shows their gear above them through walls, names dropped items on the ground, and outlines nether portals with a tracer to the nearest one. |
| `FlightTrail` | A light two-trail wake behind the elytra while gliding, with speed-reactive flames at the wingtips, instead of dbrighthd's heavier particle trail. |
| `flow-esp` | Marks chunks where lava (in the Nether) or water (in the Overworld) is still flowing, a hint that something was built or changed there. Colors can fade from fresh to mature flows; `render-distance` and the size limits tune it. |
| `pet` | Animated companion drawn on the screen, loaded entirely from a resource pack you supply (see Files and network). It walks on the screen bottom, the hotbar, the status bars and the visible Meteor HUD boxes (`screen-bottom`, `hotbar`, `status-bars`, `meteor-hud`), sleeps after `sleep-after-minutes` without input, hides beside the hotbar when a non-friend player comes within `danger-range` (`hide-on-arrival`), and can throw bottles (`bottles`). It greets you when you join, and between events it drinks, smokes and dances. It reacts to what the addon sees, such as players in range, totem pops, low elytra, trails found or lost, stash and spawner finds, landings, long flights, valuables seen in a chest or shulker box you open, a golden apple eaten, and another player writing `bender` in public chat. Its lines and sounds come from the pack (`chatter`, `line-delay`, `sounds`, and the Sound Effects group); the Silence group mutes non-alert dialogue and animation sounds during combat, regear and landing. The module info shows the pack status. |
| `rotation-detector` | Highlights logs, basalt, purpur pillars, hay bales and deepslate lying sideways, since in nature they only generate upright. Block types, `min-y`/`max-y` and `ignore-near-air` (skips surface builds) are configurable. |
| `shader` | Draws a crisp outline, an optional glow and an optional fill around entities (players, mobs, items, pearls...), nether portals, storage blocks and spawners, each with its own color. `outline-width`, `glow` and `filled` set the look. The alpha of each color also sets how opaque its outline and glow are. |
| `sign-reader` | Shows the text of nearby signs on screen, through walls, grouping the ones that overlap. |
| `sign-history` | Remembers every sign you see, per server and dimension, and marks the ones destroyed (red) or changed (yellow) since, with their original text above. Place a sign where one was destroyed, or open a changed one, and it writes the original text back on that face, then its dye color and glow from your hotbar. Signs you break or edit yourself update the history. Multiplayer only. |
| `skybox` | Replaces the Overworld sky with an animated shader sky. `style` picks Aurora, Nebula, Twilight, Storm Night, Deep Void, Black Hole or Milky Way; `end-sky` (on by default) does the same in the End with `end-style` (Nebula by default). `speed`, `intensity`, `star-density`, `quality`, the Black Hole `black-hole-elevation`, `black-hole-tilt` and `black-hole-size`, the per-style colors and the World group (`follow-world-time`, `rain-dims`, `horizon-fog-blend`) tune it. The vanilla sun, moon, stars and clouds are hidden unless `keep-celestial` or `keep-clouds` is on. |
| `speed-blur` | A radial motion blur that grows with your flight speed and keeps you sharp in the middle. Never shows on the ground. |
| `SpawnerDetector` | Finds classic monster-room dungeons (with or without spawner), activated trial spawners and shipwrecks, and scores the player traces around each room. With `auto-farm` it flies to a traced room (`auto-farm-all`: any room with a chest), digs down, mines the spawner, loots the chests and climbs out. Runs need at least `auto-min-health` and `auto-min-rockets`. On the approach it holds level when the line to the site is blocked and backs off a wall instead of sliding down it. The direct tunnel falls back to Baritone after 20 seconds without progress, or when a falling block has refilled the same spot 8 times. A Baritone path that stalls is planned again, and `auto-farm` turns `h-mine` on by itself. An empty shulker box is not counted as a find. |
| `VanityESP` | Highlights map and shulker item frames, banners, ominous vaults, buried treasure, endermen holding blocks, XP orbs and stacked chest minecarts. Each type has its own colors and tracers; buried treasure can alert in chat and add temporary waypoints. |

### Logistics (6)

Restocking and inventory handling tools.

| Meteor name | Description |
|---|---|
| `AutoFlyingRegear` | Lands on solid ground, never over lava, builds a walled box and restocks rockets, elytras, golden apples, totems and ender chests from an ender chest when one runs short (`min-rockets`, `min-elytras`...). When supplies run out (`out-of-supplies`) it stays in the box and switches modules off, or leaves the server. |
| `elytra-keeper` | Keeps a working elytra on: swaps in a fresh one when it wears out, puts one on a bare chest, and can wear a chestplate while you are hit or when another module asks for it. |
| `hotbar-refill` | Tops up hotbar stacks from your inventory before they run out, by shift-click or by pick-up and place. |
| `pearl-butler` | Walks back and forth to stay online, and loads an ender pearl stasis, by trapdoor or by walking to a spot, when a chat keyword arrives. |
| `shulker-peek` | Draws the main item of each shulker box over its icon, in inventories and on the hotbar, with a mark when the box holds several kinds of items. |
| `shulker-sorter` | Sorts the shulkers and loose items from your input chests into category chests, walking between them with Baritone. Register chests with `tag-key` and the buttons in its settings; `dry-run` reports where items would go without moving them. It pauses while another player is in sight. |

### Utility (19)

| Meteor name | Description |
|---|---|
| `auto-eat-sync` | Eats golden apples without pausing Baritone, in a safe window while flying, fighting or regearing. Below `emergency-health`, or when health drops fast, it eats first. |
| `auto-exp-plus` | Repairs armor and tools with experience bottles, restocking bottles into a chosen hotbar slot. Can swap out a worn elytra once it is repaired enough. |
| `auto-log-plus` | Disconnects you on chosen triggers: low health (with a totem check), totem pop, lethal crystal, low armor or elytra, a Y level, portals, thunderstorms, nearby players or mobs, or a frozen server. |
| `client-side-time` | Sets the displayed client-side time of day; server time and mob spawning are unaffected. |
| `Experience Trader Starter` | Switches Villager Trading on once per in-game day, at the time you choose (13:00 by default), with a fresh list of clerics to visit. |
| `f-totem` | Keeps a totem in your off hand, replaced the moment it is used. |
| `grim-air-place` | Places a block in air where your crosshair is pointing. |
| `grim-scaffold` | Places blocks directly under your feet, in the air with the Grim air place and a client prediction (`velocity-predict`), or on visible support faces. `tower` builds up anywhere, `safewalk` keeps you on the edge, and no extra movement packets are sent. |
| `h-mine` | Breaks blocks with packets, faster than holding the button. Click several blocks to queue them (`queue`, `queue-through` lines up a row), `instant` re-breaks a cleared spot, `double-break` works two blocks at once, `auto-mine` clears around enemies and `anti-crawl` stands you up. `auto-swap` silently swaps the best tool in only around the start and stop packets and back in the same tick. |
| `h-nuker` | Picks the blocks around you and mines them through `h-mine`, with its tool, timing and double break. `range`, `shape` (All, Flatten, Tunnel), `ignore-standing-block`, a `block-filter` whitelist or blacklist, `mine-order` (closest, farthest, fastest, slowest), `visible-only` and `anti-break` for worn tools. It turns `h-mine` on if needed and never changes its settings. |
| `hunterbuddy-menu` | The bee button docked to the chat (`dock-x`, `dock-y`) with a dropdown, also opened by `menu-key`. Its first entry is a glass client log window with Meteor, Baritone and mod messages only: scrolling, selection, copy, clear, save, and hidden coordinates. |
| `inventory-cleaner` | Throws out every item not on its list (or only the listed ones in blacklist mode), one stack every `delay` ticks. The hotbar is optional; works in the inventory, a crafting table or a container. |
| `kick-alarm` | Plays a sound when you get disconnected from a server: kicked, timed out or the connection failed. |
| `kill-aura-plus` | Attacks the entities you choose with the weapon that hurts them most, timed to the attack cooldown for full damage. Has target filters, `only-crits`, rotation options and pauses while eating or mining. It keeps fighting with the Meteor menu or the chat open and pauses only for containers and the inventory. `switch-mode` can hit with a silent switch to the weapon for one tick, timed to the weapon's own cooldown. While it swings, your walking direction is turned to the aim, also while Baritone walks. |
| `messenger` | Private messages in movable windows with Classic, Bubbles, Slate or Compact chat styles and an unread badge. Replies go out through `reply-command` (`msg` by default), spaced by `send-interval`. `hide-from-main-chat`, `friends-only`, `ignored-names` and `stream-mode` keep the chat clean, and `keep-history` brings conversations back next session. |
| `NoJumpDelay` | Removes the delay between jumps. |
| `Villager Trading` | Buys experience bottles from clerics with emeralds, visiting each cleric in range with Baritone while the price stays under `experience-max-price`. Restocks emeralds from a chest, drops bottles in another, then switches off and walks home. |
| `firework-delay` | Makes a firework boost last longer. It holds back the destroy packet of your rocket and your ping replies for up to `boost-duration` ms (800 by default, keep it under the server's Grim firework boost limit), then releases them. `setback-detector` (on by default) releases them at once when the server sets you back. `cooldown-after-flush` can ignore new rockets for a while after a release (0 by default, which turns it off). On every join, while it is off, it also sets two Baritone settings that only exist in the project's Baritone build back to vanilla values. |
| `hunter-mcp` | Runs a local MCP HTTP server (`127.0.0.1`, port 38870 by default) that lets an authenticated outside program read and control HunterBot. It is off until you turn it on (`auto-enable` is off). `raw-coordinates` is off by default, so coordinates are relative. |

</details>

## Commands (5)

<details>
<summary><b>Commands</b></summary>

Commands use the configured Meteor command prefix.

| Command | Description |
|---|---|
| `arealoaderreset` | Delete every AreaLoader saved profile, not just the selected one. |
| `messenger` | Open a conversation (`open <name>`), clear every conversation (`clear`), or `ignore` and `unignore` a player. |
| `sorter` | Setup and withdrawal for the shulker sorter: `input`, `dest`, `reserve`, `station`, `remove`, `list`, `get`, `categories`, `check`, `reload`, `resetfull`. |
| `trails` | List, restore, forget one or clear the trails chunk-radar remembers. |
| `bt` | Control the behavior trees. Subcommands: `bots`, `start farmerbuddy`, `switch farmerbuddy`, `stop`, `status`, `stats` (and `stats reset`), `why`, `routines`, `plugins`, `routine <slot> <name>`, `plugin <name> on` or `off`, `outputs`, `farmer zone` and `farmer reset`. HunterBot itself is started by turning TreeJava on. |

</details>

## HUD elements (29)

<details>
<summary><b>HUD elements</b></summary>

All HUD elements are registered in the `HunterBuddy` HUD group. The glass HUDs offer Glass, Flat and Glow styles.

| HUD name | Description |
|---|---|
| `ChunkRadar` | Top-down view of the 1.12 trail the chunk-radar module is following. |
| `Coords` | Current coordinates and their Overworld or Nether equivalent in a glass panel. `dimensions` shows the current one, the opposite one or both; `labels` Full, Short or None; facing direction and per-axis colors. |
| `elytra-helper` | Central flight panel: elytra durability, flight time estimates, session stats and hunt module status. |
| `ElytraStatus` | Compact one-line elytra status: speed, pitch, rockets, durability. |
| `FindsTicker` | Recent finds and sightings as a fading feed. |
| `FollowerHeading` | Heading tape for the waypoint follower: the target as a sliding diamond, the next turns as ghosts. |
| `FollowerRoute` | The follower's route as a line of milestones, with a halo on the current one and +N for the rest. |
| `HuntTally` | Session tally: portals, ender chests, shulkers, rockets, stashes, blocks. |
| `MessengerBubble` | Messenger button with three shapes, three drawn icons, Flat or Glass finishes and a colored unread badge. Click it in chat to open contacts. |
| `ModuleToast` | Fading glass notifications when a module is turned on or off, with its keybind. |
| `movement-status` | Current sneaking and sprinting status. |
| `Odometer` | Session distance on mechanical drums, lifetime total below. |
| `Performance` | Three glass capsules for FPS, ping and server TPS, colored by level and flashing on spikes and drops. A compact mode drops the title. |
| `PingMeter` | Ping with sparkline, jitter and keepalive freshness. |
| `Pitch40Cycle` | The pitch40 climb/dive cycle as a wave, with your position on it. |
| `PlayerCards` | Glass cards for players in range, nearest first: head, name, gear, distance and whether they are closing in, holding or moving away. |
| `RegearStatus` | Regear progress: station on its line, stocks and gains, counters, next-regear estimate and last event. |
| `SorterStatus` | Shulker sorter state, target, input progress, deliveries, shulkers made and alerts. |
| `SpawnerFarm` | SpawnerDetector auto-farm tally with item icons: spawners, chests, shulkers, rooms and the bot's state. |
| `SpawnerRun` | Current step of the spawner farm run while SpawnerDetector is on, as a console log, card, single line or timeline. |
| `SpeedSpectrum` | Equalizer bars driven by your speed, spiking on rocket boosts. |
| `SpiralCoverage` | AreaLoader coverage in any mode: flown legs, current leg, planned turns. |
| `SystemStats` | Heap memory and process CPU usage with compact bars and sparklines. |
| `TimerGauge` | Meteor Timer's current speed multiplier, including speeds forced by other modules. |
| `TpsCardiogram` | Server TPS as a scrolling cardiogram, flatlining on lag. |
| `Travel` | Distance, ETA and speed toward a named waypoint, checked against elytra range. |
| `hunter-say` | One line answering the chat viewers of HunterBot. |
| `HunterMinimap` | Movable and resizable local Hunter trail minimap. |
| `TreeJava` | Behavior state, active hook and path, current deadlines, leases and recent events. |

</details>

## GUI themes

HunterBuddy also registers four Meteor GUI themes: `HunterBuddy Lanterne`, `HunterBuddy Echo`, `HunterBuddy Encre` and `HunterBuddy Phosphore`. They are not modules; they appear in Meteor's list of GUI themes.

<p align="center">
  <img src=".github/theme-lanterne.png" alt="HunterBuddy Lanterne theme" width="49%">
  <img src=".github/theme-echo.png" alt="HunterBuddy Echo theme" width="49%">
</p>

<p align="center">
  <img src=".github/theme-encre.png" alt="HunterBuddy Encre theme" width="49%">
  <img src=".github/theme-phosphore.png" alt="HunterBuddy Phosphore theme" width="49%">
</p>

- Each theme has its own default font (JetBrains Mono, Share Tech Mono, IBM Plex Mono and VT323). The `font-family` setting in the theme's HunterBuddy Design group changes it. It uses an installed font family and falls back to Meteor's bundled JetBrains Mono; no font is downloaded.
- The same group has `input-background-color`, `risk-color`, `accent-text-color`, `accent-preset`, `risk-modules` (modules marked as risky) and `separator-before-modules` (draw an Encre group separator before these modules).
- Sizes follow the text height of Meteor's own font setting and update without a restart.
- In the ClickGUI, left click toggles a module and right click unfolds its settings in place under it.
- While you drag a ClickGUI window, an alignment grid appears and the window snaps to the screen edges, to other windows and to the grid. Hold Alt to drag without snapping.
- The HUD editor is drawn in the theme's colors, and shows guide lines while the selected elements line up with the screen edges, the screen center or other elements.

## Dependencies

You need **Minecraft 1.21.11**, **Java 21**, **Fabric Loader** and a **Meteor Client build for 1.21.11**.

- **Baritone** is required for automatic dungeon farming, pathfinding and travel. We recommend [HunterBuddy Baritone](https://github.com/Likon69/hunterbuddy-baritone), our fork for Minecraft 1.21.11. The elytra flight and regear helpers use fixes and APIs from this fork.
- **Xaero's Minimap, Xaero's World Map and XaeroPlus** are required for map and waypoint features, including `waypoint-follower`, chunk-radar's waypoint marks and the `Travel` HUD. Install the Fabric versions for Minecraft 1.21.11.

These mods are not included in the HunterBuddy JAR. Put them and `hunterbuddy-1.0.7.jar` in your Minecraft instance's `mods` folder, then launch with Fabric.

## Files and network

- `chunk-radar` persists its trail memory to `hunterbuddy/trails.json` (plus a backup) under the Meteor folder.
- AreaLoader routes and the lifetime odometer stats are also stored as JSON.
- `sign-history` keeps the signs it has seen in `sign-history/<server>/signs.json` under the Meteor folder; a file that fails to load is set aside as `signs.json.corrupt-<time>`.
- `old-chunk-notifier` and `visual-range-notifier` post to a Discord webhook if one is configured.
- HunterBot keeps its map memory and run state under `hunterbuddy/` in the Meteor folder (for example `hunter-memory.json`) and writes trace logs to `hunterbuddy/bt`. Its `hunter-alert-webhook` posts to a Discord webhook if you set one.
- `hunter-mcp` opens a local HTTP server when you turn it on. It keeps an access token in a file named `hunterbuddy-mcp-token.txt` in the Fabric config folder.
- `pet` needs a resource pack that you supply; HunterBuddy does not include one. The pack provides files in the `hunterbuddy` namespace: `assets/hunterbuddy/pet/rig.json` is required, together with the six part textures it names (`head`, `torso`, `left_arm`, `right_arm`, `left_leg`, `right_leg`) and the bottle texture. `pet/lines.json` (dialogue, each line with `text`, `sound` and an optional `pose`), `pet/animations.json` and `pet/sfx.json` are optional. Without a valid `rig.json` nothing is drawn and the module info reads `Resource pack missing or incomplete`; with a `rig.json` but no readable `lines.json` it reads `Ready, dialogue missing`; otherwise `Ready`. The pack is read again whenever the game reloads resources.
- `pet` keeps a few counters (`beers`, `players_fled`, `stashes_found`, `totems_lost`) in `hunterbuddy/pet-memory.json` in the Fabric config folder of your instance.

## Build

Java 21 is required. Use the included Gradle wrapper:

```powershell
.\gradlew.bat build
```

The built addon JAR is written to `build/libs/hunterbuddy-1.0.7.jar`.

## Credits and provenance

Several modules started as ports from other addons rather than being written from scratch, credited where the code itself says so:

- **Baritone** (and this project's own fork of it) — the pathfinding underneath `auto-portal`, the elytra flight processes, and the regear/travel helpers.
- **[Jeff mod](https://github.com/miles352/meteor-stashhunting-addon)** (miles352) — the firework logic `Pitch40Classic` and `elytra-auto-fly` are ported from, and the reason `VanityESP` carries that name instead of its original one.
- **riths** — Hunting Utilities ([Tim](https://github.com/rithsgit/Tim)). The idea for `pet` comes from Timi in riths's Tim addon.
- **tilley** — the polar-spiral area-loader mode, ported from `polar-spiral-efly`.
- **0xTas** — [Stardust](https://github.com/0xTas/stardust): the firework hooks of `rocket-boost` (stronger push, rocket kept alive) are ported from its `RocketMan` (GPL-3.0); the speed control built on them is our own.

## License

HunterBuddy is licensed under the [GNU General Public License v3.0](LICENSE).

Copyright (C) 2026 Likon69 — https://github.com/Likon69/HunterBuddy

You may use, study and change this code. If you distribute it, or a client or addon that contains it, you must keep this notice and the license and publish your complete source code under the GPL-3.0 as well. Closed-source clients may not include it.

Additional term under section 7(b) of the GPL-3.0: any work that contains code from HunterBuddy, modified or not, must keep the author attribution "HunterBuddy by Likon69 - https://github.com/Likon69/HunterBuddy" in its source code and in the credits or about information it shows to its users.

Versions published before 12 October 2026 were dedicated to the public domain under CC0 1.0; that dedication still applies to those versions.
