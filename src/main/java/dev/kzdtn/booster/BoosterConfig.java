package dev.kzdtn.booster;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class BoosterConfig {
    public enum Profile { PERFORMANCE, EXTREME, ADAPTIVE }
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kz-mobile-booster.properties");
    public static Profile profile = Profile.PERFORMANCE;
    public static boolean adaptive = true;
    public static int targetFps = 45;
    public static int performanceRenderDistance = 8;
    public static int extremeRenderDistance = 5;
    public static double performanceEntityDistance = 0.75;
    public static double extremeEntityDistance = 0.40;
    public static boolean minimalParticlesInExtreme = true;

    private BoosterConfig() {}

    public static void load() {
        Properties p = new Properties();
        if (!Files.exists(FILE)) { save(); return; }
        try (InputStream in = Files.newInputStream(FILE)) {
            p.load(in);
            try { profile = Profile.valueOf(p.getProperty("profile", "PERFORMANCE").toUpperCase()); }
            catch (IllegalArgumentException ignored) { profile = Profile.PERFORMANCE; }
            adaptive = Boolean.parseBoolean(p.getProperty("adaptive", "true"));
            targetFps = clamp(parseInt(p, "targetFps", 45), 20, 120);
            performanceRenderDistance = clamp(parseInt(p, "performanceRenderDistance", 8), 4, 16);
            extremeRenderDistance = clamp(parseInt(p, "extremeRenderDistance", 5), 2, 12);
            performanceEntityDistance = clamp(parseDouble(p, "performanceEntityDistance", .75), .25, 1);
            extremeEntityDistance = clamp(parseDouble(p, "extremeEntityDistance", .40), .10, 1);
            minimalParticlesInExtreme = Boolean.parseBoolean(p.getProperty("minimalParticlesInExtreme", "true"));
        } catch (IOException e) {
            System.err.println("[KZ Mobile Booster] Config read failed: " + e.getMessage());
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("profile", profile.name());
        p.setProperty("adaptive", Boolean.toString(adaptive));
        p.setProperty("targetFps", Integer.toString(targetFps));
        p.setProperty("performanceRenderDistance", Integer.toString(performanceRenderDistance));
        p.setProperty("extremeRenderDistance", Integer.toString(extremeRenderDistance));
        p.setProperty("performanceEntityDistance", Double.toString(performanceEntityDistance));
        p.setProperty("extremeEntityDistance", Double.toString(extremeEntityDistance));
        p.setProperty("minimalParticlesInExtreme", Boolean.toString(minimalParticlesInExtreme));
        try {
            Files.createDirectories(FILE.getParent());
            try (OutputStream out = Files.newOutputStream(FILE)) { p.store(out, "KZ Mobile Booster"); }
        } catch (IOException e) {
            System.err.println("[KZ Mobile Booster] Config save failed: " + e.getMessage());
        }
    }

    public static void cycleProfile() {
        profile = switch (profile) {
            case PERFORMANCE -> Profile.EXTREME;
            case EXTREME -> Profile.ADAPTIVE;
            case ADAPTIVE -> Profile.PERFORMANCE;
        };
        adaptive = profile == Profile.ADAPTIVE;
        save();
    }
    private static int parseInt(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, Integer.toString(d))); }
        catch (NumberFormatException e) { return d; }
    }
    private static double parseDouble(Properties p, String k, double d) {
        try { return Double.parseDouble(p.getProperty(k, Double.toString(d))); }
        catch (NumberFormatException e) { return d; }
    }
    private static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
    private static double clamp(double v, double min, double max) { return Math.max(min, Math.min(max, v)); }
}
