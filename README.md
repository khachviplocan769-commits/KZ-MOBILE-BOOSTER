# KZ Mobile Booster

**KZ Mobile Booster** is an independent client-side performance project for Minecraft Java 1.21.11, with Android/PojavLauncher as a primary target.

## Design

The project follows a measurement-first approach rather than blindly applying popular mod presets.

- **Device telemetry:** samples client FPS, JVM heap pressure, garbage-collector time, logical CPU count and Android-runtime hints.
- **Adaptive governor:** uses sustained low/high-FPS samples and memory-pressure signals with hysteresis. It reduces visual workload conservatively and restores quality more slowly.
- **Entity visibility distance:** adjusts the client's entity render-distance scale; it does not delete entities or change server simulation.
- **Profiles:** Performance, Extreme and Adaptive.
- **Diagnostics:** press F6 to show the latest telemetry sample.
- **Controls:** F8 cycles profiles; F7 toggles adaptive mode.

## Important limitations

This is a client-side mod. It cannot reduce server-side mob AI/ticking, force server chunk generation, or guarantee a fixed FPS increase. JVM heap telemetry is not the same as total Android device RAM or thermal state. Android detection is informational and does not claim access to device temperature.

## Build

Requires JDK 21 and Gradle. Run:

```sh
gradle --no-daemon build
```

The distributable mod JAR is produced in `build/libs/`.
