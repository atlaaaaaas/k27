# k27 — OneClient / Ornithe 1.8.9

Client-side osu!mania-style hit indicators with an in-game editor.

## Target platform

This workspace is migrated from Legacy Fabric's Yarn/intermediary generation 1 setup to the **Ornithe 1.8.9 Gen 2** toolchain used by OneClient. It uses the Ornithe-published Legacy Yarn build 4 mapping artifact, Ploceus, and OSL.

- Minecraft: 1.8.9
- OneClient platform: Ornithe
- Fabric Loader: 0.20.1+
- Ploceus / Loom: 1.15-SNAPSHOT
- OSL: 0.17.1
- Mappings: `net.legacyfabric:legacy-yarn:1.8.9+build.4:v2` (Gen 2)
- Output bytecode: Java 8

OneClient's published 1.8.9 instance currently requires Java 25 to **run the game**. That is separate from this mod's Java 8 bytecode target. Use the Java runtime required by the OneClient instance.

## Build

Install Gradle 9.2.1 and JDK 21 or newer, then run:

```bash
gradle clean build
```

The remapped distributable JAR is in `build/libs/` (expected name: `k27-0.2.0.jar`). Do not install the `-sources.jar`.

## Controls

- **Left Shift + Caps Lock**: open the editor while in a world.
- **Escape**: close the editor.
- Drag a lane to move it; use arrow keys to nudge it (hold Shift for 10 px).
- In the right panel, click the left/right side of a row to decrease/increase or cycle its value.

Settings are saved to `config/k27.json`.

## Notes

- This is a OneClient/Ornithe Gen 2 project, not the old Legacy Fabric Gen 1 build.
- The Mixin refmap is explicitly generated and included in the config to avoid shipping development-only class names.
- The project has been source-migrated, but this environment does not have Gradle/JDK 25 or the OneClient runtime installed, so a real local compile-and-launch test cannot be claimed here. Build it with Gradle and test the resulting JAR in a copied OneClient instance before replacing any existing files.
