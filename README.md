# k27 — Minecraft 1.8.9 (Legacy Fabric)

Client-side osu!mania-style hit indicators with an in-game GUI editor.

## Build

Requirements: JDK 21 and Gradle 9.2.1 (the project targets Java 8 bytecode).

```bash
gradle clean build
```

The distributable mod jar is `build/libs/k27-0.1.0.jar` (do not use the `-sources.jar`).
GitHub Actions runs the same build on pushes, pull requests, and manual dispatch; download the `k27-minecraft-1.8.9` artifact from the workflow run.

## Runtime

- Minecraft: **1.8.9**
- Fabric Loader: **0.20.1**
- Yarn: **1.8.9+build.604**
- Fabric API: not required by this source tree
- Java runtime: use the Java version required by your Legacy Fabric 1.8.9 instance; the mod itself is compiled to Java 8 bytecode.

## Controls

- **Left Shift + Caps Lock**: open the k27 editor while in a world.
- **Escape**: close the editor.
- Drag an indicator to move it; use arrow keys to nudge it (hold Shift for 10 px).
- In the right panel, click the left/right side of a row to decrease/increase or cycle its value.

Settings are saved to `config/k27.json`.

## Compatibility notes

This source package is configured for **Legacy Fabric + Yarn build 604**. It is not yet a verified OneClient/Ornithe build. OneClient's runtime in the supplied `latest.log` exposes a different Minecraft class namespace, so the three original mixin targets are not found there; that is why the mod appears in the list but its editor shortcut and indicators do not run.

The metadata version expansion has been corrected so the built mod reports `0.1.0` rather than the literal `${version}`. This does not by itself port the mixins to OneClient. Do not treat a successful compile under Legacy Fabric as proof of OneClient compatibility.


## 1.8.9 compile fix
- `Mc.isCritical` now uses only fields available in the configured Legacy Fabric 1.8.9 mappings.
- The previous draft referenced `isOnLadder()`, `isInWater()`, and `isRiding()`, which are not present under the selected Yarn names and caused `compileJava` to fail.
- Critical-hit detection currently uses falling + airborne as a conservative compatibility check. In rare cases (such as climbing or swimming while falling), the indicator may classify a hit as critical when vanilla would not.
