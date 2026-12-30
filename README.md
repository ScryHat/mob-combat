# ScryHat Mob Combat

Server-authoritative melee for Minecraft 26.2 (Java 25), plus opt-in,
datapack-defined dungeon encounters. Install the matching mod and dependencies
on the server and every client. The registry namespace remains
`wayward_realms_mob_combat` for existing saves.

## Installation

- Fabric Loader 0.20.1 with Fabric API 0.156.0+26.2, **or** NeoForge 26.2.0.95.
- [Better Combat](https://modrinth.com/mod/better-combat) 3.2.2, Cloth Config
  26.2.155 and Player Animation Library 1.3.1 for the matching game/loader.
- Optional: [Entity Skills](https://github.com/ScryHat/entity-skills) with
  Spell Engine 1.10.9 and Spell Power 1.6.2 for stock skills and shared melee;
  [Damage Types](https://github.com/ScryHat/damage-types) 0.3.0 for typed
  extra hits, ignition and provider resistance attributes; Skill Gems for
  Energy drain. These are separate installations, not bundled dependencies.

## Baseline melee

Adult zombies and melee piglins use a committed wind-up, one collision check at
impact, then recovery. Sword users in the `wayward_realms_mob_combat:humanoid_melee`
entity-type tag can use the same system at either age. This intercepts existing
melee goals and Brain attacks; it does not grant ranged mobs new AI. Unsupported
models, custom goals, swimming, riders and active item use are outside the adapter.

Attack timing uses the weapon's normal cooldown scaled by intrinsic attack speed,
excluding duplicate equipment modifiers. Missing speed defaults to one second
unarmed. `config/wayward-realms-mob-combat.properties` supports `enabled`,
`fallback_interval_ticks` and per-type values such as `minecraft.zombie.interval_ticks=20`.
Intervals are measured start to start and include wind-up.

Mainhand swords have a 20% chance of a shield-blockable overhead strike for
double damage in a narrow forward volume. Heavy duration is twice normal, with
impact at 60%. A standard zombie's heavy takes twice that again (52 ticks for
an ordinary sword, contact at 31). Its red warning fills along the committed
direction until impact. Circling out of the volume avoids the hit.

## Authoring encounters

No wilderness, spawner or structure scan runs. A privileged function must opt
in at the point of summoning. A later `execute as` cannot enroll an existing mob.

```mcfunction
execute summon minecraft:zombie run wrmobcombat enroll 1
execute summon minecraft:zombie run wrmobcombat enroll 3 example:ring
```

Use difficulty 1–5. The optional third argument binds **one** ability by ID.
An unbound mob never selects an ability from a list. Normal rolls store only a
no-reroll marker. Enhanced mobs receive `wr.veteran`, `wr.elite` or `wr.champion`,
and their equipment drop chances are zeroed. Script bosses separately. The
command cannot undo a vanilla summon if enrollment fails.

Put the following in `data/wayward_realms_mob_combat/dungeon/encounters.json`
in a server datapack. This small example deliberately forces Veteran in the
third row to make the ring easy to test; no encounter defaults ship in the jar.

```json
{
  "weights": [[100,0,0,0],[50,50,0,0],[0,100,0,0],[0,50,50,0],[0,0,50,50]],
  "strength_weights": [70,25,5],
  "tiers": {
    "normal":   {"health":1,"damage":1,"control_resistance":0,"modifiers":0},
    "veteran":  {"health":2,"damage":1.2,"control_resistance":0.25,"modifiers":1},
    "elite":    {"health":3,"damage":1.3,"control_resistance":0.5,"modifiers":2},
    "champion": {"health":4,"damage":1.4,"control_resistance":0.75,"modifiers":3}
  },
  "pools": {
    "offensive":["wayward_realms_mob_combat:brutal"],
    "defensive":["wayward_realms_mob_combat:armored"],
    "special":["wayward_realms_mob_combat:swift"]
  },
  "abilities": [
    {
      "id":"example:ring","action":"nova","radius_blocks":5,
      "windup_ticks":20,"cooldown_ticks":120,
      "damage":{"type":"minecraft:mob_attack","amount":4},
      "on_hit":[{"effect":"minecraft:slowness","duration_ticks":60,"amplifier":0}]
    },
    {
      "id":"example:cast","action":"skill","skill":"example:my_registered_spell",
      "optional":true,"power":4,"cooldown_ticks":160
    }
  ]
}
```

`/reload` replaces the active data on the next lookup. Missing or malformed
required configuration fails closed. Saved ranks, rolled strengths and
start-to-start ability cooldowns are not rerolled. Active casts are interrupted
if their definition changes. Use stable IDs across reloads.

### Abilities

The managed melee AI checks its existing hostile target, distance, allies,
creative/spectator state and line of sight. It locks facing on commitment.
Losing the target, changing weapons, losing sight or leaving a supported state
interrupts the warning without refunding the cooldown. No action creates
targets or spawns reinforcements.

- `nova`: a terrain-projected disk (0.5–16 blocks). Specify `damage`,
  `on_hit`, or both. Effects on a damaging pulse require a successful hit;
  effect-only pulses check eligibility without synthetic damage. A pulse
  considers the current target, opposing players when targeting a player,
  and mobs actively targeting the caster, not nearby neutral bystanders.
- `skill`: reference an installed Entity Skills-compatible spell by registry ID.
  By default, the provider supplies wind-up, range and cone/disk geometry.
  `windup_ticks` can override preparation for standard casts. `power` defaults
  to native power. Entity Skills owns the one release, target filtering and
  the delayed weapon impact for its custom sweep; Mob Combat does not replay
  spell impacts. Projectile arrival is not the release tick.

### Modifiers and payloads

Each integer percentage row totals 100. Rank columns are Normal, Veteran,
Elite and Champion. Slot counts 0–3 mean none, one offensive or defensive,
one ordinary plus special, or one of each. Unsupported optional entries are
removed before selection. No substitute is invented for an empty category.
Bare tiered entries roll independently after slot selection, regardless of
rank or difficulty. Without `strength_weights` they use I. Fix a strength with
`{"effect":"wayward_realms_mob_combat:armored","strength":2}`.

`armored` grants 4/6/8 armor, `shielded` grants 15/25/35% of rank-scaled health
as a one-time absorption buffer, and `swift` gives 20% movement speed.
`brutal` gives 10/20/30% more physical damage, `frenzied` speeds managed
attacks by 15/25/35%, and `executioner` gives 25/50/75% more damage below
30% victim HP. `draining` uses Skill Gems' actual drain operation (3/5/8).
`crushing` is unavailable without a shield-cost provider.

Optional `payloads` is an object keyed by modifier ID. The following are
examples; also include the desired effects in the appropriate pools.

```json
{
  "wayward_realms_mob_combat:venomous": {
    "on_hit":[{"effect":"minecraft:poison","duration_ticks":[40,60,80],"amplifier":0}]
  },
  "wayward_realms_mob_combat:incendiary": {
    "optional":true,"ignite":{"damage_per_second":[1,1.5,2],"seconds":[2,3,3]}
  },
  "wayward_realms_mob_combat:glacial": {
    "optional":true,"damage":{"type":"damagetypes:frost_attack","amount":[1,2,3],"extra":true}
  },
  "wayward_realms_mob_combat:frostborn": {
    "optional":true,"resistance_attribute":"damagetypes:frost_resistance"
  }
}
```

Damage, durations and amplifiers accept a scalar or three tier values.
`incendiary`, `glacial`, `electrifying` and `venomous` take generic hit
payloads. A successful unblocked hit can trigger each modifier once per target
per 60 ticks. `extra` and `ignite` use the provider's public operations; no
forced immunity reset or local elemental stacking is used. Damage Types owns
native reactions, mitigation, mob settings and poison dose limits.
`flameproof`, `frostborn`, `grounded` and `arcane_ward` grant 25/50/75 additive
points to configured attributes, never another incoming damage multiplier.
The `control` mob-effect tag shortens only tagged control durations; knockback
is independent. The `physical` damage-type tag can refine hit classification.
Both tags use the mod namespace.

## Development

```sh
./gradlew --no-daemon :engine:test :fabric:build :neoforge:build
./gradlew --no-daemon :fabric:runGametest :neoforge:runGametest :fabric:runClientGametest
```

The normal build needs only JDK 25 and access to the configured public Maven
repositories. Test-only resources are synthetic. For combined server tests,
put the three optional mod jars (Entity Skills, Skill Gems, Damage Types) into
separate `fabric/` and `neoforge/` subdirectories of an external directory.
Pass `-PskillsTestDir=/path/to/directory` to both server GameTest tasks. The
test runtime resolves Spell Engine and Spell Power separately. The Gradle
wrapper is Apache-2.0 licensed; see its script headers and embedded license.

## Build and release policy

Pull requests, non-`main` branches and tags run read-only checks. A push to
`main` runs the same Java 25 engine tests and Fabric and NeoForge builds before
calling the shared ScryHat publisher. A failed check blocks publication.

Mob Combat is unreleased. Merge its shared catalog registration first. Only
a new release intent in the root `release.json` requests publication. For an
intentional release, update `mod_version` in `gradle.properties` alongside
the manifest. The publisher does not inject a version: both built JAR
descriptors must match the manifest exactly.

Use exactly three fields: `version`, `channel` and a plain-text `changelog`.
Pair `x.y.z` with `stable` or `x.y.z-beta.N` with `beta`. A version bump,
tag or successful build alone does not publish a release or update the catalog.
