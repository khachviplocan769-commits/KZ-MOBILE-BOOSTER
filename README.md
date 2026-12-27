# KZ Mobile Booster

**KZ Mobile Booster** is an independent client-side performance project for Minecraft Java 1.21.11, with Android/PojavLauncher as a primary target.

## Design

The project follows a measurement-first approach rather than blindly applying popular mod presets.

- **Device telemetry:** samples client FPS, JVM heap pressure, garbage-collector time, logical CPU count and Android-runtime hints.
- **Adaptive governor:** uses sustained low/high-FPS samples and memory-pressure signals with hysteresis. It reduces visual workload conservatively and restores quality more slowly.
- **Scene workload governor (mobile):** every 10 client ticks classifies inventory/menu screens, dense entity scenes, close entity combat, Elytra travel and steep downward camera angles. It temporarily lowers client render/entity distance and restores settings gradually. It does not iterate or delete entities.
- **Scene diagnostics:** press F6 to view FPS/JVM telemetry together with the most recently classified scene, client entity count, active render-distance caps and current render settings.
- **Profiles:** Performance, Extreme and Adaptive.
- **Controls:** F8 cycles profiles; F7 toggles adaptive mode.

## Current optimization scope

The scene governor is a first safe control layer, not a complete fix for renderer bottlenecks. Inventory handling currently reduces the cost of the world behind the screen; it does not replace inventory/item rendering. Entity crowding is estimated from the client entity count. Elytra handling reduces visual distance but does not change the server's chunk generation or the client's internal chunk task scheduler. The downward-view response is a conservative render-distance cap, not a block-mesh optimization. PvP handling only activates when a living entity is targeted in a sufficiently populated scene.

True fixes for GUI item rendering, entity renderer culling, chunk build/upload scheduling, and terrain section rendering require targeted renderer instrumentation and profiling on the actual Mali device.

## Important limitations

This is a client-side mod. It cannot reduce server-side mob AI/ticking, force server chunk generation, or guarantee a fixed FPS increase. JVM heap telemetry is not the same as total Android device RAM or thermal state. Android detection is informational and does not claim access to device temperature. F6 reports scene classifications and option values; it is not a GPU profiler and does not report GPU frame time.

## Build

Requires JDK 21 and Gradle. Run:

```sh
gradle --no-daemon build
```

The distributable mod JAR is produced in `build/libs/`.
