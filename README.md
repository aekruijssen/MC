# MC

Minecraft projects: mods, textures and resources.

## Mods

| Mod | Folder | Minecraft | Status |
|---|---|---|---|
| Printing Press | [mods/printing-press](mods/printing-press) | 1.20.1 (Fabric) | Working |
| Villagers | [mods/villagers](mods/villagers) | 1.20.1 (Fabric) | Phase 0 done. See its [project plan](mods/villagers/PROJECT_PLAN.md) |

Each mod is its own Gradle project: `cd mods/<mod>` and run `./gradlew build` (JDK 17).

## Branches

- `master`: stable
- `develop`: integration of all mods
- `<mod>`: a mod's main branch (e.g. `printing-press`, `villagers`)
- `<mod>-phaseN`: work for one phase, merged into `<mod>` and then `develop` when its tests pass

## What's in git

Only our own source code, resources and build scripts. Minecraft's own files (game jars, remapped
game code, assets, libraries, worlds) are never committed or distributed. See [.gitignore](.gitignore).
Mod code is open source under each mod's `LICENSE`.
