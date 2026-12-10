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

## Indicator styles (per lane, Editor > Style tab)

- **XP_BAR** (default): Minecraft experience-bar look - dark empty bar with a black frame, hits appear as bevelled sticks.
- **CLASSIC**: the original flat translucent bar.
- **ONECONFIG**: rounded translucent bar and pill-shaped notes (radius adjustable).

Other per-lane options: opacity, corner radius, fade-out, idle auto-hide, hex/palette colors (dealt / crit / taken).

## Notes

- This is a OneClient/Ornithe Gen 2 project, not the old Legacy Fabric Gen 1 build.
- The Mixin refmap is explicitly generated and included in the config to avoid shipping development-only class names.
- The project has been source-migrated, but this environment does not have Gradle/JDK 25 or the OneClient runtime installed, so a real local compile-and-launch test cannot be claimed here. Build it with Gradle and test the resulting JAR in a copied OneClient instance before replacing any existing files.

## Editor (Shift + Caps Lock by default)

- Left: drag lanes in the world (snaps to screen edges / center / other lanes, hold Ctrl to bypass), arrows nudge (Shift = x10)
- Right panel: lane list (checkbox = show/hide), tabs **Layout / Style / Label / Global**, mouse-wheel scroll, hover for tips
- Shortcuts: Tab next lane, Delete remove, Ctrl+D duplicate, Ctrl+Z undo, Ctrl+Y redo, ESC close
- Layout: anchor + offset positioning (stays put when GUI scale changes), per-lane scale
- Style: XP_BAR / CLASSIC / ONECONFIG, opacity, corner radius, bar color + alpha, HEX colors
- Global: HUD master switch, snapping, reg timeout, reset all

## Sprint hits

Hits landed while sprinting (the ones that get extra knockback in 1.8) can be marked per lane: `Style > Sprint mark` = MARKER (small tick under the bar, keeps crit/normal colors), COLOR (recolors the note, crit wins) or OFF. Sprint state is read client-side at the moment of the swing.

## Trade advantage gauge

A gauge (add/remove with `+Gauge` in the editor, one per config) that shows who is winning the exchange from the *flow* of hits - not their size:

- **Momentum**: your hit rate minus the opponent's, fast average (1.5 s) minus slow average (5 s). The arrow shows which way the fight is swinging.
- **Combo chance**: from the last 5 hit intervals of each side in the current fight - how short (10 ticks = 1.8 i-frame spacing is ideal), how steady, and whether the chain is still alive. Shown as `yours opponent's` percentages.
- **Knockback**: the horizontal speed at the moment of each hit nudges its weight slightly (default +-15%, `Knockback` row, 0 = off).
- The gauge is always visible by default. Outside a fight (no hit for `Reset after` ticks) it returns to the center and all stats reset.
- Gauge = `Reaction x momentum + (1 - Reaction) x (your chance - their chance)`, smoothed. Tune everything in the editor's **Trade** tab.
- Lanes get an optional **Predict band** (Label tab): the part of the bar where your previous note should be when the next hit keeps your rhythm.

### Latency compensation and spacing (Trade tab)

- **Latency comp** (default ON): your own combo rhythm is measured from the *swing* time of each confirmed hit instead of the server-confirm time, which removes network jitter from your cadence stats. The **Predict band** on your lanes is then shifted earlier by your measured swing-to-confirm delay (`Est. latency`), so it shows when to *click*, not when the hit will land. Turn it off to use confirm times everywhere.
- **Spacing** (default 25%, 0 = off): the opponent is the player you last landed a hit on (or the nearest player when you are hit first). Each tick the gauge gets a +/- push from *pressure* - how fast each of you moves toward the other (knockback included): you advancing or the opponent being pushed back raises it, being pushed back lowers it. It fades out between 5 and 9 blocks of distance and is neutral when nobody is moving. Hits landed near max reach (2-3 blocks) also get a small extra weight, for both sides.
- **Show distance**: optional distance readout (blocks) next to the gauge.
