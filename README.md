# Argon

Multithreaded and GPU optimizations for a much faster Minecraft.

Client-side Fabric mod targeting Minecraft `26.2`, `26.3`, and `26.4` (including `26.4.1`).

## Features

All features live in the Argon settings screen (Title Screen, Pause Menu, Video Settings, Mod Menu, or Sodium config). Every toggle and tuning slider stages changes until you click **Apply**.

**Graphics**
- **Cull Leaves**: skips drawing occluded leaf faces inside trees. Turns off automatically if More Culling is installed.
- **Optimize Text Rendering**: optimizes how text is drawn across menus, chat and signs.
- **Optimize Block Entities**: bakes idle block entities (chests, shulker boxes, signs, banners, bells, pots, skulls, beds, lecterns, and more) into chunks with per-type toggles and ambient occlusion controls.

**World**
- **Fast Chunk Loading**: rewrites chunk scheduling to push more chunks each tick with ping and TPS limits. Optional light-wait and send-sync skips stay off by default.
- **Async Structure Locator**: runs `/locate`, Ender Eyes, exploration maps, and dolphin treasure searches asynchronously.
- **Optimize Advancements**: rewrites how advancement checks run during gameplay. Turns off automatically if AchievementOptimizer is installed.

**Misc**
- **Fast Server List**: refreshes multiplayer server pings asynchronously in parallel.
- **Fast Resource Packs**: optimizes resource packs and speeds up loading across threads.
- **Fast Startup**: optimizes startup with parallel reload workers to speed up game launch and reloads.

## Requirements

- Minecraft `26.2`, `26.3`, `26.4`, or `26.4.1`
- Fabric Loader `>= 0.20.1`
- Fabric Language Kotlin `>= 1.14.4+kotlin.2.5.0`
- Java 25+

Optional:
- Mod Menu
- Sodium

## Building

Requires JDK 25 and Gradle (Stonecutter builds all target versions and the universal `26.x` bundle):

```powershell
gradle chiseledBuild
```

Output JARs are written to:
- `build-jars/26.2/`
- `build-jars/26.3/`
- `build-jars/26.4/`
- `universal/`

## Issues

Report bugs or mod conflicts at [Issues](https://github.com/pvplatency/Argon/issues). Include your Minecraft version, Argon version, installed mods, and full `latest.log` or crash report.

## License

Licensed under [CC BY-NC-SA 4.0](LICENSE). You must give attribution, you may not use it commercially or resell it, and any modifications must be shared under the same license.
