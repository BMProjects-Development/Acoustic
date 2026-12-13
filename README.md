# Acoustic

<div align="center">
<img width="400" height="400" alt="Acoustic-Icon" src="https://github.com/user-attachments/assets/d64c54db-4944-4506-b7b3-da10e444d6ce" />
</div>

Server-driven audio playback for NeoForge mods.

Acoustic lets a server-side mod start, stop, and update custom OGG sounds on
selected clients. It is built for ambience, scripted music, boss themes, events,
and other cases where vanilla `sounds.json` playback is too limited.

[Russian version](README.ru.md)

## Features

- Server-side API for targeted sound playback.
- Runtime filter presets, echo, tremolo and stereo balance.
- Pause, seek and group controls for nearby players and teammates.
- Direct OGG streaming from mod assets.
- Loop counts, infinite loops, start offsets, and end offsets.
- Fade in, fade out, runtime volume changes, and runtime pitch changes.
- Continuous positional audio for world positions, entities, and attachments.
- Extensible emitter types for models, bones, and third-party render libraries.
- Optional player predicates evaluated on the server before packets are sent.
- Music arbitration for exclusive tracks that can fade or block vanilla music.
- Kotlin DSL and Java-friendly entry points.

## Requirements

- Minecraft `1.21.1`
- NeoForge `21.1.x`
- Kotlin for Forge `5.9+`

Acoustic is a library-style mod. It does not add gameplay content by itself; it
provides an API that other mods and server logic can use.

## Asset Layout

Place audio files in the standard Minecraft resource location layout:

```text
src/main/resources/assets/<namespace>/sounds/<path>.ogg
```

For example, this resource:

```text
src/main/resources/assets/mymod/sounds/ambient/cave.ogg
```

is played with:

```kotlin
ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave")
```

## Kotlin Usage

```kotlin
val sound = ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave")

val instanceId = Acoustic.soundManager
    .play(sound, players)
    .loop()
    .fadeIn(2f)
    .fadeOut(3f)
    .volume(0.8f)
    .condition { player -> player.isUnderWater }
    .execute()

Acoustic.soundManager
    .update(instanceId, players)
    .volume(0.4f, transition = 1.5f)
    .pitch(0.8f, transition = 0.25f)
    .execute()

Acoustic.soundManager
    .stop(instanceId, players)
    .fadeOut(2f)
    .execute()
```

## Java Usage

```java
ResourceLocation sound = ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave");

String instanceId = AcousticApi.play(sound, player)
        .loop()
        .fadeIn(2.0F)
        .fadeOut(3.0F)
        .volume(0.8F)
        .condition(target -> target.isUnderWater())
        .execute();

AcousticApi.update(instanceId, player)
        .volume(0.4F, 1.5F)
        .pitch(0.8F, 0.25F)
        .execute();

AcousticApi.stop(instanceId, player)
        .fadeOut(2.0F)
        .execute();
```

## Playback Controls

- `category(SoundSource.PLAYERS)` selects the Minecraft mixer category for a sound. The default is `MASTER`.
- `loop()` repeats forever.
- `loop(1)` plays once.
- `loop(N)` plays exactly `N` times.
- `start(seconds)` starts inside the file.
- `end(seconds)` stops at a file offset; negative values mean end of file.
- `fadeIn(seconds)` and `fadeOut(seconds)` apply to the active segment.
- `fadeIn(seconds, repeatOnLoop = false)` applies fade-in only to the first
  loop cycle; `fadeOut(seconds, repeatOnLoop = false)` applies fade-out only to
  the final loop cycle.
- `exclusive()` lets a sound participate in music arbitration and block vanilla
  music until it ends or is stopped.
- `priority(value)` lets higher-priority Acoustic tracks fade out lower-priority
  managed tracks.

## Effects and multiplayer controls

To cue several tracks together, give each a distinct ID and the same
`startAt` tick. Here the server selects players within 48 blocks of
`center` (a `Vec3`) in `level` (a `ServerLevel`).

```kotlin
val listeners = AcousticAudience.nearby(level, center, 48.0)
val group = ResourceLocation.fromNamespaceAndPath("mymod", "caves")
val start = level.gameTime + 40L
val audio = Acoustic.soundManager

val id = audio.play(sound, listeners)
    .group(group).startAt(start).loop()
    .effects(AcousticEffects.CAVE.tremolo(3f, 0.15f))
    .execute()
```

Each client waits for the specified game time. Late packets start immediately.
Client clocks, emitter availability and OGG loading affect timing. Playback
does not automatically correct drift.

Use these commands at different points in the game. A group selects sounds
on each recipient, including pending sounds. Its name is independent of
any instance ID with the same text.

```kotlin
audio.updateGroup(group, listeners).pause().execute()
audio.updateGroup(group, listeners).resume().execute()
audio.update(id, listeners).seek(12f).effects(AcousticEffects.RADIO).execute()
audio.update(id, listeners).rewind().clearEffects().execute()
audio.stopGroup(group, listeners).fadeOut(1.5f).execute()
```

`teamOf(player, false)` selects online scoreboard teammates across dimensions,
excluding the player. It returns an empty list for a player without a team.
The default includes the player. Both selectors produce snapshots. Keep the
original list to stop playback for listeners who have left the area. New
arrivals do not join automatically. Play, update and stop evaluate
`condition` on the server at execution time.

```java
var team = AcousticAudience.teamOf(player, false);
AcousticApi.updateGroup(group, team)
    .condition(target -> target.isUnderWater())
    .effects(AcousticEffects.UNDERWATER)
    .volume(0.65F, 0.3F)
    .execute();
```

| Control | Effect |
| --- | --- |
| `highPass(hz)`, `lowPass(hz)` | Attenuate lows and highs respectively. Range 0-20,000 Hz, 0 disables the filter |
| `balance(value)` | From -1 (left) to 1 (right). Mono is unaffected |
| `echo(seconds, mix)` | One delayed copy up to 2 s later. Wet mix from 0 to 1 |
| `tremolo(hz, depth)` | Volume modulation up to 30 Hz, depth from 0 to 1 |

`AcousticEffects` methods return new presets. Start with `AcousticEffects.NONE`,
`CAVE`, `RADIO` or `UNDERWATER`. Calling `effects(...)` replaces the whole
preset. Omitting it from an update preserves the existing effects.

`seek` uses seconds from the start of the file, clamped to the current
segment. `rewind()` returns to the segment start. Both preserve loop bounds
and repeat counts. Queued audio still plays, so seeks and effect changes
can take about half a second at pitch 1. Pausing freezes volume and pitch
transitions and releases music priority. Stopping a pending or paused sound
takes effect immediately. Clients can query `AcousticClientManager.isPlaying(id)`,
`isPaused(id)` and `groupMembers(group)`.

## Client Playback

The built-in listener emitter works in menus. For a custom emitter with a registry-independent codec, register a tracker factory with `AcousticClientEmitters.registerIndependent(type, factory)`. Use `AcousticEmitters.serialize(emitter)` to pass the emitter to a local `PlayAcousticSoundPayload` and choose its mixer via `category`.

## Standalone 3D sources

Reuse an `AcousticSource3D` across playbacks. `play3D` folds stereo OGG into
mono before applying effects so OpenAL can position the sound. Ordinary
`play` preserves the original channels. Stereo balance has no effect in 3D.

```kotlin
val speaker = AcousticSource3D.at(10.0, 64.0, -4.0)
    .range(48f)
    .cone(25f, 80f, 0.15f, Vec3(0.0, 0.0, 1.0))

val id = Acoustic.soundManager.play3D(sound, speaker, players)
    .loop().fadeIn(0.4f).execute()
```

This speaker faces +Z. Its gain is full within 25 degrees of the axis,
drops to 15% between 25 and 80 degrees, then stays at 15%.
Distance attenuation applies separately.
Without a cone the sound radiates in all directions.

```java
var engine = AcousticSource3D.follow(entity).range(64F).doppler();
AcousticApi.play3D(sound, engine, players).loop().execute();
```

- `follow(entity)` uses the entity's facing and velocity. `attachTo(id)`
  follows a named attachment. Use `from(emitter)` for a custom emitter.
- A cone without an explicit axis uses `AcousticEmitterTransform.forward`.
  A missing direction leaves the source omnidirectional.
- `doppler()` accounts for source and listener motion along their shared axis.
  Supply emitter velocity in blocks per tick. Strength ranges from 0 to 4.
  The effect is off by default. Strength 1 uses 343 blocks/s as the speed of sound.
- `play(sound, players).source3D(speaker)` is equivalent to `play3D`.
  Change the position, attachment or range later with `update(id, players)`.
  Channel format, cone and Doppler settings are chosen at startup.
  To spatialize an ordinary stereo stream, restart it with `play3D`.

### Sound Physics Remastered

Clients can optionally install [Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered).
Acoustic uses Minecraft's normal channels so the physics mod can apply its
own reverb and block occlusion according to its settings. Enable its
`updateMovingSounds` option for moving sources. When an asynchronous stream
starts, Acoustic supplies the sound category and ID for its specific OpenAL
channel. This extra hook targets `1.21.1-1.5.5` and is skipped if the method
does not match. Leave Acoustic echo off to avoid layering it with reverb.
Spatial positioning, cones and Doppler also work without the mod.

## Positional Sources

Sounds can originate at a fixed world position or follow a moving entity:

Use mono OGG for positional sounds with ordinary `play`.
Use `play3D` to position stereo files.

```kotlin
Acoustic.soundManager
    .play(sound, players)
    .at(10.0, 64.0, -4.0)
    .range(48f)
    .execute()

Acoustic.soundManager
    .play(sound, players)
    .follow(entity, AcousticEntityAnchor.CENTER)
    .range(32f)
    .execute()
```

Standard Minecraft `EntityAttachment` points are supported as well:

```kotlin
Acoustic.soundManager
    .play(sound, players)
    .attachTo(entity, EntityAttachment.NAME_TAG)
    .execute()
```

Changing the source of an active sound does not restart its OGG stream:

```kotlin
Acoustic.soundManager
    .update(instanceId, players)
    .follow(otherEntity)
    .execute()
```

## Model and Bone Attachments

A renderer that already calculates a bone's world position can publish it
through the push API. The attachment ID must be derived identically on the
server and client.

```kotlin
val attachmentId = ResourceLocation.fromNamespaceAndPath(
    "mymod",
    "entity/$entityUuid/bone/engine",
)

// Client: keep this handle for the lifetime of the model or attachment owner.
val handle = AcousticClientAttachments.register(attachmentId)
handle.update(boneWorldPosition)

// Server: playback follows the published attachment.
Acoustic.soundManager
    .play(sound, players)
    .attachTo(AcousticAttachments.named(attachmentId))
    .sourceTimeout(5f)
    .execute()

// Client: close when the owner is permanently removed.
handle.close()
```

`markTemporarilyUnavailable()` can be used when a model was not evaluated due
to culling. A playing sound keeps its last position instead of being interrupted.
Before the first position arrives, playback and its timeline wait for the source;
`sourceTimeout(0f)` disables that wait limit.

For integrations that need pull-based or otherwise custom behavior, define an
`AcousticEmitterType<T>` with a `Codec<T>` and register its client factory through
`AcousticClientEmitters.register(type, factory)`. Trackers report `Relative`,
`Available`, `Pending`, `TemporarilyUnavailable`, or `Removed`, so Acoustic does
not need a direct dependency on the model library.

## Building

Use the bundled Gradle wrapper:

```powershell
.\gradlew.bat build
```

The release jar is produced under `build/libs`.
