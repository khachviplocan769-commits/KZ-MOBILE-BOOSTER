# KZ Mobile Booster

<p align="center">
  <img src="src/main/resources/assets/kz_mobile_booster/icon.png" alt="KZ Mobile Booster logo" width="220">
</p>


**KZ Mobile Booster** is an independent client-side performance project for Minecraft Java 1.21.11, with Android/PojavLauncher as a primary target.

## Design

The project follows a measurement-first approach rather than blindly applying popular mod presets.

- **Device telemetry:** samples client FPS, JVM heap pressure, garbage-collector time, logical CPU count and Android-runtime hints.
- **Adaptive governor:** uses sustained low/high-FPS samples and memory-pressure signals with hysteresis. It reduces visual workload conservatively and restores quality more slowly.
- **Scene workload governor (mobile):** every 10 client ticks classifies inventory/menu screens, dense entity scenes, close entity combat, Elytra travel and steep downward camera angles. It temporarily lowers client render/entity distance and restores settings gradually. It does not iterate or delete entities.
- **Scene diagnostics:** press F6 to view FPS/JVM telemetry together with the most recently classified scene, client entity count, nearby dropped-item count, active render-distance caps and current render settings.
- **Smart dropped-item render culling:** when at least 32 dropped items are detected within 24 blocks, the client skips rendering distant item entities beyond a conservative radius (16 blocks, or 12 blocks for very dense piles). The item entities remain in the world; pickup, physics and despawn behavior are unchanged. The item currently targeted by the crosshair is never culled. This can be disabled with `smartDroppedItemCulling=false` in `config/kz-mobile-booster.properties`.
- **Profiles:** Performance, Extreme and Adaptive.
- **Controls:** F8 cycles profiles; F7 toggles adaptive mode.

## Current optimization scope

The scene governor is a first optimization layer, not a complete fix for renderer bottlenecks. Inventory handling currently reduces the cost of the world behind the screen; it does not replace inventory-screen item rendering. Dropped-item culling is the first targeted renderer optimization and is activated only in dense nearby loot piles. General living-entity renderer optimization, chunk build/upload scheduling, and terrain section rendering still require targeted profiling on the actual Mali device. Elytra handling reduces visual distance but does not change server chunk generation or the client's internal chunk task scheduler. The downward-view response is a conservative render-distance cap, not a block-mesh optimization. PvP handling only activates when a living entity is targeted in a sufficiently populated scene.

## Important limitations

This is a client-side mod. It cannot reduce server-side mob AI/ticking, force server chunk generation, or guarantee a fixed FPS increase. JVM heap telemetry is not the same as total Android device RAM or thermal state. Android detection is informational and does not claim access to device temperature. F6 reports scene classifications and option values; it is not a GPU profiler and does not report GPU frame time.

## Build

Requires JDK 21 and Gradle. Run:

```sh
gradle --no-daemon build
```

The distributable mod JAR is produced in `build/libs/`.
