package com.hitmusic;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Audio {
    public static SoundInstance current = null;
    public static String currentTitle = "";
    public static final String[] END_MODES = {"Berhenti", "Lanjut", "Acak", "Ulangi"};

    private static long startedAt = 0L;
    private static List<String[]> customCache = null;

    private static final String[][] VANILLA_HITS = {
            {"Orb XP", "minecraft:entity.experience_orb.pickup"},
            {"Level Up", "minecraft:entity.player.levelup"},
            {"Panah Kena", "minecraft:entity.arrow.hit_player"},
            {"Crit", "minecraft:entity.player.attack.crit"},
            {"Anvil", "minecraft:block.anvil.land"},
            {"Bell", "minecraft:block.bell.use"}
    };

    private static final String[][] VANILLA_SONGS = {
            {"Cat", "minecraft:music_disc.cat"},
            {"Pigstep", "minecraft:music_disc.pigstep"},
            {"Otherside", "minecraft:music_disc.otherside"},
            {"Chirp", "minecraft:music_disc.chirp"},
            {"Mellohi", "minecraft:music_disc.mellohi"},
            {"Stal", "minecraft:music_disc.stal"},
            {"Relic", "minecraft:music_disc.relic"}
    };

    private Audio() {}

    private static boolean exists(String path) {
        ResourceManager rm = MinecraftClient.getInstance().getResourceManager();
        return rm.getResource(Identifier.of("hitmusic", path)).isPresent();
    }

    public static int endMode() {
        return Math.floorMod(Config.getInt("music.mode", 1), END_MODES.length);
    }

    public static List<String[]> hits() {
        List<String[]> list = new ArrayList<>();
        if (exists("sounds/hit.ogg")) {
            list.add(new String[]{"Custom (hit.ogg)", "hitmusic:hit"});
        }
        for (String[] s : VANILLA_HITS) list.add(s);
        return list;
    }

    // Baca daftar lagu dari songs.txt yang dibuat build.yml (format: id|judul). Tanpa batas jumlah.
    private static List<String[]> loadCustom() {
        List<String[]> list = new ArrayList<>();
        try {
            ResourceManager rm = MinecraftClient.getInstance().getResourceManager();
            Optional<Resource> r = rm.getResource(Identifier.of("hitmusic", "songs.txt"));
            if (r.isPresent()) {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(r.get().getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty()) continue;
                        int bar = line.indexOf('|');
                        if (bar <= 0) continue;
                        String id = line.substring(0, bar).trim();
                        String title = line.substring(bar + 1).trim();
                        if (title.isEmpty()) title = id;
                        if (exists("sounds/" + id + ".ogg")) {
                            list.add(new String[]{title, "hitmusic:" + id});
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (list.isEmpty()) {
            for (int i = 1; i <= 100; i++) {
                if (exists("sounds/song" + i + ".ogg")) {
                    list.add(new String[]{"Lagu " + i, "hitmusic:song" + i});
                }
            }
        }
        return list;
    }

    public static List<String[]> songs() {
        if (customCache == null) {
            List<String[]> c = loadCustom();
            if (!c.isEmpty()) {
                customCache = c;
            } else {
                List<String[]> out = new ArrayList<>();
                for (String[] s : VANILLA_SONGS) out.add(s);
                return out;
            }
        }
        List<String[]> list = new ArrayList<>(customCache);
        for (String[] s : VANILLA_SONGS) list.add(s);
        return list;
    }

    public static void playHit() {
        List<String[]> hits = hits();
        if (hits.isEmpty()) return;
        String[] h = hits.get(Math.floorMod(Config.hitIndex, hits.size()));
        SoundEvent ev = SoundEvent.of(Identifier.of(h[1]));
        MinecraftClient.getInstance().getSoundManager()
                .play(PositionedSoundInstance.master(ev, 1.0f, Config.hitVol / 100f));
    }

    public static void playSong() {
        List<String[]> songs = songs();
        if (songs.isEmpty()) return;
        String[] s = songs.get(Math.floorMod(Config.songIndex, songs.size()));
        stopSong();
        SoundEvent ev = SoundEvent.of(Identifier.of(s[1]));
        current = PositionedSoundInstance.master(ev, 1.0f, Config.songVol / 100f);
        currentTitle = s[0];
        startedAt = System.currentTimeMillis();
        MinecraftClient.getInstance().getSoundManager().play(current);
    }

    public static void stopSong() {
        if (current != null) {
            MinecraftClient.getInstance().getSoundManager().stop(current);
            current = null;
        }
        currentTitle = "";
    }

    public static boolean isPlaying() {
        if (current == null) return false;
        if (System.currentTimeMillis() - startedAt < 1500L) return true;
        return MinecraftClient.getInstance().getSoundManager().isPlaying(current);
    }

    // Dipanggil tiap tick: kalau lagu selesai sendiri, lanjut sesuai mode "Setelah Selesai".
    public static void tick(MinecraftClient mc) {
        if (current == null) return;
        if (mc.world == null) {
            current = null;
            currentTitle = "";
            return;
        }
        if (isPlaying()) return;
        current = null;
        currentTitle = "";
        int mode = endMode();
        if (mode == 0) return;
        List<String[]> songs = songs();
        int n = songs.size();
        if (n == 0) return;
        int cur = Math.floorMod(Config.songIndex, n);
        if (mode == 1) {
            Config.songIndex = Math.floorMod(cur + 1, n);
        } else if (mode == 2 && n > 1) {
            int next = cur;
            while (next == cur) next = (int) (Math.random() * n);
            Config.songIndex = next;
        }
        Config.save();
        playSong();
    }
}
