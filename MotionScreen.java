package com.hitmusic;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MotionScreen extends Screen {
    private static final String[] CATS = {"Audio", "Lagu", "Radar", "Mining", "Ore", "Area", "Visual", "Survival", "Titik", "HUD"};
    private static final int C_AUDIO = 0;
    private static final int C_LAGU = 1;
    private static final int C_RADAR = 2;
    private static final int C_MINING = 3;
    private static final int C_ORE = 4;
    private static final int C_AREA = 5;
    private static final int C_VISUAL = 6;
    private static final int C_SURV = 7;
    private static final int C_TITIK = 8;
    private static final int C_HUD = 9;

    private static final int[] THEMES = {0x3A9BFF, 0xA06BFF, 0xFF5A5A, 0x35D36B, 0xFFA030};
    private static final String[] THEME_NAMES = {"Biru", "Ungu", "Merah", "Hijau", "Oranye"};
    private static final int[] TREE_RADII = {8, 12, 16, 24};

    private static final int ROW_H = 26;
    private static final int ROW_GAP = 3;

    private static int cat = 0;
    private static String query = "";
    private static int page = 0;
    private static long openedAt = 0L;
    private static long catAt = 0L;
    private static long lastNano = 0L;
    private static float indicatorY = -1.0f;
    private static final Map<String, Float> ANIM = new HashMap<>();
    private static final Map<String, Long> RIPPLE = new HashMap<>();

    private static final class Item {
        int cat;
        int kind; // 0 toggle, 1 cycle, 2 action, 3 lagu
        String label;
        String value;
        boolean on;
        int num;
        Runnable act;
    }

    private final List<Item> all = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private List<String[]> hits;
    private List<String[]> songs;
    private TextFieldWidget field = null;

    private int px;
    private int py;
    private int pw;
    private int ph;
    private int sideW;
    private int catH;
    private int contentX;
    private int contentW;
    private int listTop;
    private int rows;

    public MotionScreen() {
        super(Text.literal("MOTION CLT"));
        openedAt = System.nanoTime();
        catAt = openedAt;
        indicatorY = -1.0f;
    }

    static int accent() {
        return THEMES[Math.floorMod(Config.getInt("gui.theme", 0), THEMES.length)];
    }

    // ---------- helper tombol tak terlihat (pola sama seperti GUI lama) ----------
    private ButtonWidget invisible(int x, int y, int w, int h, Runnable action) {
        ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.empty(), btn -> action.run())
                .dimensions(x, y, w, h).build());
        b.setAlpha(0.0f);
        return b;
    }

    // ---------- helper item ----------
    private Item add(int ci, int kind, String label, boolean on, String value, Runnable act) {
        Item it = new Item();
        it.cat = ci;
        it.kind = kind;
        it.label = label;
        it.on = on;
        it.value = value;
        it.act = act;
        all.add(it);
        return it;
    }

    private void toggle(int ci, String label, boolean on, Runnable flip) {
        add(ci, 0, label, on, "", () -> {
            flip.run();
            Config.save();
            clearAndInit();
        });
    }

    private void cycle(int ci, String label, String value, Runnable next) {
        add(ci, 1, label, false, value, () -> {
            next.run();
            Config.save();
            clearAndInit();
        });
    }

    private void action(int ci, String label, String value, Runnable act) {
        add(ci, 2, label, false, value, act);
    }

    private static String fmt(BlockPos p) {
        return p == null ? "belum diset" : p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private void stopPick() {
        Feature pm = Modules.get("pickmine");
        if (pm != null && pm.isOn()) pm.setOn(false, MinecraftClient.getInstance());
    }

    private void setPos(int n) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        BlockPos p = mc.player.getBlockPos();
        if (n == 1) Config.pos1 = p;
        else Config.pos2 = p;
        Config.save();
        clearAndInit();
    }

    private void setBase(boolean set) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (set && mc.player != null) Config.base = mc.player.getBlockPos();
        else if (!set) Config.base = null;
        Config.save();
        clearAndInit();
    }

    // ---------- isi menu ----------
    private void buildAll() {
        final int n = Math.max(1, songs.size());
        final int curSong = Math.floorMod(Config.songIndex, n);

        // Audio
        toggle(C_AUDIO, "Musik", Audio.isPlaying(), () -> {
            if (Audio.isPlaying()) Audio.stopSong();
            else Audio.playSong();
        });
        action(C_AUDIO, "Lagu Sebelumnya", "<<", () -> {
            Config.songIndex = Math.floorMod(Config.songIndex - 1, n);
            Config.save();
            if (Audio.isPlaying()) Audio.playSong();
            clearAndInit();
        });
        action(C_AUDIO, "Lagu Berikutnya", ">>", () -> {
            Config.songIndex = Math.floorMod(Config.songIndex + 1, n);
            Config.save();
            if (Audio.isPlaying()) Audio.playSong();
            clearAndInit();
        });
        action(C_AUDIO, "Lagu Acak", "Acak", () -> {
            Config.songIndex = (int) (Math.random() * n);
            Config.save();
            Audio.playSong();
            clearAndInit();
        });
        cycle(C_AUDIO, "Setelah Selesai", Audio.END_MODES[Audio.endMode()],
                () -> Config.setInt("music.mode", (Audio.endMode() + 1) % Audio.END_MODES.length));
        cycle(C_AUDIO, "Volume Lagu", Config.songVol + "%", () -> Config.songVol = Config.nextVol(Config.songVol));
        toggle(C_AUDIO, "Suara Hit", Config.hitEnabled, () -> Config.hitEnabled = !Config.hitEnabled);
        cycle(C_AUDIO, "Jenis Suara Hit", hits.get(Math.floorMod(Config.hitIndex, hits.size()))[0],
                () -> Config.hitIndex = Math.floorMod(Config.hitIndex + 1, hits.size()));
        cycle(C_AUDIO, "Volume Hit", Config.hitVol + "%", () -> Config.hitVol = Config.nextVol(Config.hitVol));
        action(C_AUDIO, "Tes Suara Hit", "Putar", () -> Audio.playHit());

        // Lagu (daftar semua lagu)
        for (int i = 0; i < songs.size(); i++) {
            final int idx = i;
            Item it = add(C_LAGU, 3, songs.get(i)[0], Audio.isPlaying() && i == curSong, "", () -> {
                Config.songIndex = idx;
                Config.save();
                Audio.playSong();
                clearAndInit();
            });
            it.num = i + 1;
        }

        // Radar
        toggle(C_RADAR, "Spawner ESP", Config.showSpawner, () -> Config.showSpawner = !Config.showSpawner);
        toggle(C_RADAR, "Chest ESP", Config.showChest, () -> Config.showChest = !Config.showChest);
        toggle(C_RADAR, "Kotak Tembus", Config.espBox, () -> Config.espBox = !Config.espBox);
        toggle(C_RADAR, "Garis Arah", Config.tracer, () -> Config.tracer = !Config.tracer);
        toggle(C_RADAR, "Daftar di HUD", Config.showList, () -> Config.showList = !Config.showList);
        cycle(C_RADAR, "Kalibrasi FOV", Config.getInt("esp.fovcal", 100) + "%", () -> {
            int v = Config.getInt("esp.fovcal", 100);
            Config.setInt("esp.fovcal", v >= 110 ? 90 : v + 5);
        });
        toggle(C_RADAR, "Bobbing Layar", MinecraftClient.getInstance().options.getBobView().getValue(), () -> {
            net.minecraft.client.option.SimpleOption<Boolean> bob = MinecraftClient.getInstance().options.getBobView();
            bob.setValue(!bob.getValue());
        });

        // Mining
        add(C_MINING, 0, "Auto Mine", AutoMine.running && !AutoMine.oreSearch, "", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (AutoMine.running) {
                AutoMine.stop(mc, "Auto Mine dihentikan");
                clearAndInit();
            } else {
                stopPick();
                AutoMine.start(mc, false);
                if (AutoMine.running) this.close();
            }
        });
        cycle(C_MINING, "Mode Gali", Config.getInt("mine.mode", 0) == 1 ? "3x3 Depan" : "Biasa",
                () -> Config.setInt("mine.mode", Config.getInt("mine.mode", 0) == 1 ? 0 : 1));
        cycle(C_MINING, "Kecepatan", AutoMine.SPEEDS[Config.mineSpeed], () -> Config.mineSpeed = (Config.mineSpeed + 1) % 3);
        cycle(C_MINING, "Kehalusan Kamera", AutoMine.SMOOTHS[Config.mineSmooth], () -> Config.mineSmooth = (Config.mineSmooth + 1) % 3);
        cycle(C_MINING, "Jarak Gali", (Config.getInt("mine.range10", 45) / 10.0) + " blok", () -> {
            int cur = Config.getInt("mine.range10", 45);
            Config.setInt("mine.range10", cur >= 45 ? 30 : cur + 5);
        });
        toggle(C_MINING, "Batas Aman", Config.getBool("mine.protect", true),
                () -> Config.setBool("mine.protect", !Config.getBool("mine.protect", true)));
        toggle(C_MINING, "Acak Manusia", Config.mineJitter, () -> Config.mineJitter = !Config.mineJitter);
        toggle(C_MINING, "Auto Jalan", Config.autoWalk, () -> Config.autoWalk = !Config.autoWalk);
        toggle(C_MINING, "Hammer 3x3", Config.pick3, () -> Config.pick3 = !Config.pick3);
        toggle(C_MINING, "Tampil Batas", Config.getBool("mine.showBox", true),
                () -> Config.setBool("mine.showBox", !Config.getBool("mine.showBox", true)));
        final Feature pm = Modules.get("pickmine");
        if (pm == null) {
            action(C_MINING, "Pickaxe Lurus", "N/A", () -> {
            });
        } else {
            add(C_MINING, 0, "Pickaxe Lurus", pm.isOn(), "", () -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                pm.setOn(!pm.isOn(), mc);
                if (pm.isOn()) this.close();
                else clearAndInit();
            });
        }
        cycle(C_MINING, "Mode Lurus", Config.getInt("pick.mode", 0) == 1 ? "Auto" : "Manual",
                () -> Config.setInt("pick.mode", Config.getInt("pick.mode", 0) == 1 ? 0 : 1));

        // Ore
        add(C_ORE, 0, "Cari Ore", AutoMine.running && AutoMine.oreSearch, "", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (AutoMine.running) {
                AutoMine.stop(mc, "Cari Ore dihentikan");
                clearAndInit();
            } else {
                stopPick();
                AutoMine.start(mc, true);
                if (AutoMine.running) this.close();
            }
        });
        cycle(C_ORE, "Target Ore", AutoMine.ORES[AutoMine.oreMode()],
                () -> Config.setInt("mine.ore", (AutoMine.oreMode() + 1) % AutoMine.ORES.length));
        toggle(C_ORE, "Ore Tertutup", AutoMine.oreHidden(), () -> Config.setBool("mine.hidden", !AutoMine.oreHidden()));

        // Area
        action(C_AREA, "Posisi 1", fmt(Config.pos1), () -> setPos(1));
        action(C_AREA, "Posisi 2", fmt(Config.pos2), () -> setPos(2));
        action(C_AREA, "Hapus Area", "Hapus", () -> {
            Config.pos1 = null;
            Config.pos2 = null;
            Config.save();
            clearAndInit();
        });
        toggle(C_AREA, "Panic /spawn", Config.panic, () -> Config.panic = !Config.panic);
        cycle(C_AREA, "Radius Panic", AutoMine.RADII[Config.panicRadius] + "m",
                () -> Config.panicRadius = (Config.panicRadius + 1) % AutoMine.RADII.length);

        // Visual
        final Feature fb = Modules.get("fullbright");
        if (fb == null) {
            action(C_VISUAL, "Fullbright", "N/A", () -> {
            });
        } else {
            toggle(C_VISUAL, "Fullbright", fb.isOn(), () -> fb.setOn(!fb.isOn(), MinecraftClient.getInstance()));
        }
        final Feature fc = Modules.get("freecam");
        if (fc == null) {
            action(C_VISUAL, "Freecam", "N/A", () -> {
            });
        } else {
            add(C_VISUAL, 0, "Freecam", fc.isOn(), "", () -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                fc.setOn(!fc.isOn(), mc);
                if (fc.isOn()) this.close();
                else clearAndInit();
            });
        }
        cycle(C_VISUAL, "Speed Freecam", "x" + Config.getInt("freecam.speed", 2),
                () -> Config.setInt("freecam.speed", Config.getInt("freecam.speed", 2) % 4 + 1));
        toggle(C_VISUAL, "Auto Sprint", Config.autoSprint, () -> Config.autoSprint = !Config.autoSprint);

        // Survival
        final Feature tree = Modules.get("autotree");
        if (tree == null) {
            action(C_SURV, "Auto Tebang", "N/A", () -> {
            });
        } else {
            add(C_SURV, 0, "Auto Tebang", tree.isOn(), "", () -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                tree.setOn(!tree.isOn(), mc);
                if (tree.isOn()) this.close();
                else clearAndInit();
            });
        }
        cycle(C_SURV, "Radius Tebang", Config.getInt("tree.radius", 12) + " blok", () -> {
            int cur = Config.getInt("tree.radius", 12);
            int next = TREE_RADII[0];
            for (int i = 0; i < TREE_RADII.length; i++) {
                if (TREE_RADII[i] == cur) {
                    next = TREE_RADII[(i + 1) % TREE_RADII.length];
                    break;
                }
            }
            Config.setInt("tree.radius", next);
        });
        toggle(C_SURV, "Tanam Ulang", Config.getBool("tree.replant", true),
                () -> Config.setBool("tree.replant", !Config.getBool("tree.replant", true)));
        toggle(C_SURV, "Auto Respawn", Config.getBool("survival.respawn", false),
                () -> Config.setBool("survival.respawn", !Config.getBool("survival.respawn", false)));

        // Titik (waypoint)
        final Waypoints.WP cur = Waypoints.current();
        toggle(C_TITIK, "Tampil Titik", Waypoints.show, () -> {
            Waypoints.show = !Waypoints.show;
            Waypoints.save();
        });
        cycle(C_TITIK, "Pilih Titik", cur == null ? "-" : cur.name, () -> {
            if (!Waypoints.list.isEmpty()) {
                Waypoints.selected = Math.floorMod(Waypoints.selected + 1, Waypoints.list.size());
            }
        });
        action(C_TITIK, "Tambah Titik", "Di Sini", () -> {
            Waypoints.addHere(MinecraftClient.getInstance());
            clearAndInit();
        });
        action(C_TITIK, "Hapus Titik", "Terpilih", () -> {
            Waypoints.removeSelected();
            clearAndInit();
        });
        if (cur == null) {
            action(C_TITIK, "Titik Aktif", "-", () -> {
            });
        } else {
            toggle(C_TITIK, "Titik Aktif", cur.on, () -> {
                cur.on = !cur.on;
                Waypoints.save();
            });
        }

        // HUD
        action(C_HUD, "Edit HUD", "Buka", () -> MinecraftClient.getInstance().setScreen(new HudEditScreen(this)));
        action(C_HUD, "Reset HUD", "Reset", () -> {
            HudLayout.resetAll();
            Config.save();
            clearAndInit();
        });
        action(C_HUD, "Set Base", fmt(Config.base), () -> setBase(true));
        action(C_HUD, "Hapus Base", "Hapus", () -> setBase(false));
        cycle(C_HUD, "Tema GUI", THEME_NAMES[Math.floorMod(Config.getInt("gui.theme", 0), THEMES.length)],
                () -> Config.setInt("gui.theme", (Config.getInt("gui.theme", 0) + 1) % THEMES.length));
    }

    // ---------- layout + tombol ----------
    @Override
    protected void init() {
        all.clear();
        shown.clear();
        field = null;
        hits = Audio.hits();
        songs = Audio.songs();

        pw = Math.min(470, this.width - 8);
        ph = Math.min(290, this.height - 8);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        sideW = Math.max(70, Math.min(90, pw / 5));
        catH = Math.max(14, Math.min(22, (ph - 54) / CATS.length));
        contentX = px + sideW + 8;
        contentW = pw - sideW - 16;
        listTop = py + 56;
        rows = Math.max(1, (ph - 106 + ROW_GAP) / (ROW_H + ROW_GAP));

        buildAll();

        for (int i = 0; i < CATS.length; i++) {
            final int idx = i;
            invisible(px + 2, py + 28 + i * catH, sideW - 4, catH, () -> {
                if (cat != idx || !query.isEmpty()) {
                    cat = idx;
                    query = "";
                    page = 0;
                    catAt = System.nanoTime();
                }
                clearAndInit();
            });
        }

        field = new TextFieldWidget(this.textRenderer, contentX + 4, py + 33, contentW - 8, 14, Text.literal("Cari"));
        field.setMaxLength(32);
        field.setText(query);
        field.setChangedListener(s -> {
            query = s;
            page = 0;
            catAt = System.nanoTime();
            refilter();
        });
        addSelectableChild(field);

        for (int r = 0; r < rows; r++) {
            final int slot = r;
            invisible(contentX, listTop + r * (ROW_H + ROW_GAP), contentW, ROW_H, () -> clickRow(slot));
        }

        int pagerY = py + ph - 46;
        invisible(contentX, pagerY, 40, 18, () -> page = Math.max(0, page - 1));
        invisible(contentX + 44, pagerY, 40, 18, () -> page = Math.min(pages() - 1, page + 1));

        refilter();
    }

    private int pages() {
        return Math.max(1, (shown.size() + rows - 1) / rows);
    }

    private void refilter() {
        shown.clear();
        String q = query.trim().toLowerCase();
        for (Item it : all) {
            if (q.isEmpty()) {
                if (it.cat != cat) continue;
            } else if (!it.label.toLowerCase().contains(q)) {
                continue;
            }
            shown.add(it);
        }
        page = Math.max(0, Math.min(page, pages() - 1));
    }

    private void clickRow(int slot) {
        int idx = page * rows + slot;
        if (idx >= shown.size()) return;
        Item it = shown.get(idx);
        RIPPLE.put("r:" + it.cat + ":" + it.label, System.nanoTime());
        it.act.run();
    }

    // ---------- util gambar ----------
    private String trimTo(String s, int maxW) {
        if (this.textRenderer.getWidth(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && this.textRenderer.getWidth(t + "...") > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static float ease(float t) {
        float u = 1.0f - clamp01(t);
        return 1.0f - u * u * u;
    }

    private static int c(int alpha, int rgb) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    private static int lerpRgb(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + ((((b >> 16) & 255) - ((a >> 16) & 255)) * t));
        int g = (int) (((a >> 8) & 255) + ((((b >> 8) & 255) - ((a >> 8) & 255)) * t));
        int bl = (int) ((a & 255) + (((b & 255) - (a & 255)) * t));
        return (r << 16) | (g << 8) | bl;
    }

    private void chip(DrawContext ctx, int x, int y, int w, int h, String text, boolean hover, int acc, int alpha) {
        ctx.fill(x, y, x + w, y + h, c(alpha, hover ? 0x2F3A55 : 0x1C2233));
        ctx.fill(x, y + h - 1, x + w, y + h, c(alpha, hover ? acc : 0x2A3350));
        int tw = this.textRenderer.getWidth(text);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal(text), x + (w - tw) / 2, y + (h - 8) / 2,
                0xFF000000 | lerpRgb(acc, 0xFFFFFF, 0.5f));
    }

    private static float smooth(String key, float target, float dt, float speed) {
        float cur = ANIM.containsKey(key) ? ANIM.get(key) : target;
        cur += (target - cur) * (1.0f - (float) Math.exp(-dt * speed));
        ANIM.put(key, cur);
        return cur;
    }

    // ---------- render ----------
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);

        int acc = accent();
        long now = System.nanoTime();
        float dt = lastNano == 0L ? 0.016f : Math.min(0.05f, (now - lastNano) / 1.0e9f);
        lastNano = now;

        float e = ease((now - openedAt) / 280.0e6f);
        int a = (int) (e * 255.0f);
        int oy = (int) ((1.0f - e) * 18.0f);
        int y0 = py + oy;
        float ct = clamp01((now - catAt) / 320.0e6f);
        float pulse = 0.5f + 0.5f * (float) Math.sin(now / 4.0e8);

        // glow + border
        ctx.fill(px - 3, y0 - 3, px + pw + 3, y0 + ph + 3, c((int) (a * 0.10f * (0.6f + 0.4f * pulse)), acc));
        ctx.fill(px - 2, y0 - 2, px + pw + 2, y0 + ph + 2, c((int) (a * 0.20f), acc));
        ctx.fill(px - 1, y0 - 1, px + pw + 1, y0 + ph + 1, c(a, lerpRgb(0x10131C, acc, 0.75f)));

        // body gradient
        for (int gy = 0; gy < ph; gy += 2) {
            float gt = gy / (float) ph;
            ctx.fill(px, y0 + gy, px + pw, y0 + Math.min(ph, gy + 2), c(Math.min(a, 0xF8), lerpRgb(0x121829, 0x08090F, gt)));
        }

        // sidebar
        ctx.fill(px, y0, px + sideW, y0 + ph, c(a, 0x06070C));
        ctx.fill(px + sideW, y0, px + sideW + 1, y0 + ph, c(a, lerpRgb(0x0E0E16, acc, 0.45f)));

        if (e > 0.3f) {
            int tcol = 0xFF000000 | lerpRgb(acc, 0xFFFFFF, 0.2f + 0.3f * pulse);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("\u00a7lMOTION"), px + 10, y0 + 8, tcol);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("\u00a7lCLT"), px + 10, y0 + 18, 0xFFFFFFFF);
        }

        // indikator kategori (bergeser halus)
        float targetY = py + 28 + cat * catH;
        if (indicatorY < 0.0f) indicatorY = targetY;
        indicatorY += (targetY - indicatorY) * (1.0f - (float) Math.exp(-dt * 16.0f));
        int iy = (int) indicatorY + oy;
        if (query.isEmpty()) {
            ctx.fill(px + 3, iy, px + sideW - 3, iy + catH - 1, c((int) (a * 0.22f), acc));
            ctx.fill(px + 3, iy, px + 5, iy + catH - 1, c(a, acc));
        }
        for (int i = 0; i < CATS.length; i++) {
            int ty = py + 28 + i * catH;
            boolean hv = mouseX >= px && mouseX <= px + sideW && mouseY >= ty && mouseY < ty + catH;
            int color = (i == cat && query.isEmpty()) ? 0xFFFFFFFF : (hv ? 0xFFD0E4FF : 0xFF8FA0B8);
            if (e > 0.3f) {
                ctx.drawTextWithShadow(this.textRenderer, Text.literal(CATS[i]), px + 12, ty + oy + (catH - 8) / 2, color);
            }
        }

        // strip pencarian
        ctx.fill(contentX, y0 + 30, contentX + contentW, y0 + 49, c(a, 0x0E1220));
        ctx.fill(contentX, y0 + 48, contentX + contentW, y0 + 49, c(a, lerpRgb(0x1C2233, acc, 0.5f)));
        if (field != null && oy == 0) {
            field.render(ctx, mouseX, mouseY, 0.0f);
            if (field.getText().isEmpty()) {
                ctx.drawTextWithShadow(this.textRenderer, Text.literal("cari modul / lagu..."),
                        contentX + 9, py + 36, 0xFF666E80);
            }
        }

        // baris item
        for (int r = 0; r < rows; r++) {
            int idx = page * rows + r;
            if (idx >= shown.size()) break;
            Item it = shown.get(idx);
            float er = ease(ct * 1.6f - r * 0.09f);
            if (er <= 0.01f) continue;
            int ra = (int) (a * er);
            int xo = (int) ((1.0f - er) * 14.0f);
            int ry = listTop + r * (ROW_H + ROW_GAP);
            int ryy = ry + oy;
            int rx = contentX + xo;
            boolean hv = mouseX >= contentX && mouseX <= contentX + contentW && mouseY >= ry && mouseY <= ry + ROW_H;
            String key = it.cat + ":" + it.label;
            float h = smooth("h:" + key, hv ? 1.0f : 0.0f, dt, 16.0f);
            float tp = 0.0f;
            if (it.kind == 0 || it.kind == 3) {
                tp = smooth("t:" + key, it.on ? 1.0f : 0.0f, dt, 14.0f);
            }

            int bg = lerpRgb(0x161B28, 0x20283A, h);
            if (it.kind == 0 || it.kind == 3) bg = lerpRgb(bg, lerpRgb(0x161B28, acc, 0.36f), tp);
            ctx.fill(rx + 1, ryy + 2, rx + contentW + 1, ryy + ROW_H + 2, c((int) (ra * 0.35f), 0x000000));
            ctx.fill(rx, ryy, rx + contentW, ryy + ROW_H, c(ra, bg));
            ctx.fill(rx, ryy, rx + 3, ryy + ROW_H, c(ra, lerpRgb(0x2A3350, acc, Math.max(h, tp))));
            if (h > 0.05f) {
                ctx.fill(rx, ryy + ROW_H - 1, rx + contentW, ryy + ROW_H, c((int) (ra * h), acc));
            }
            Long rt = RIPPLE.get("r:" + key);
            if (rt != null) {
                float rp = (now - rt) / 320.0e6f;
                if (rp < 1.0f) {
                    int inset = (int) ((1.0f - rp) * (contentW / 2));
                    ctx.fill(rx + inset, ryy, rx + contentW - inset, ryy + ROW_H, c((int) (ra * 0.26f * (1.0f - rp)), 0xFFFFFF));
                }
            }

            if (er > 0.4f) {
                if (it.kind == 3) {
                    ctx.drawTextWithShadow(this.textRenderer, Text.literal(it.num + "."), rx + 10, ryy + 9, 0xFF8FA0B8);
                    ctx.drawTextWithShadow(this.textRenderer, Text.literal(trimTo(it.label, contentW - 100)),
                            rx + 34, ryy + 9, it.on ? 0xFF6BFF9A : 0xFFFFFFFF);
                    if (it.on) {
                        ctx.drawTextWithShadow(this.textRenderer, Text.literal("memutar"),
                                rx + contentW - 8 - this.textRenderer.getWidth("memutar"), ryy + 9, 0xFF6BFF9A);
                    }
                } else {
                    ctx.drawTextWithShadow(this.textRenderer, Text.literal(trimTo(it.label, contentW - 60)),
                            rx + 10, ryy + 5, 0xFFFFFFFF);
                    if (it.kind == 0) {
                        ctx.drawTextWithShadow(this.textRenderer, Text.literal(it.on ? "ON" : "OFF"), rx + 10, ryy + 15,
                                it.on ? 0xFF6BFF9A : 0xFF8A93A6);
                    } else {
                        ctx.drawTextWithShadow(this.textRenderer, Text.literal(trimTo(it.value, contentW - 50)),
                                rx + 10, ryy + 15, 0xFF000000 | lerpRgb(acc, 0xFFFFFF, 0.55f));
                    }
                }
            }
            if (it.kind == 0) {
                int tx = rx + contentW - 36;
                int ty = ryy + 7;
                ctx.fill(tx, ty, tx + 28, ty + 12, c(ra, lerpRgb(0x3B4252, 0x35D36B, tp)));
                int kx = tx + 1 + (int) (16.0f * tp);
                ctx.fill(kx, ty + 1, kx + 10, ty + 11, c(ra, 0xFFFFFF));
            } else if ((it.kind == 1 || it.kind == 2) && er > 0.4f) {
                ctx.drawTextWithShadow(this.textRenderer, Text.literal(">"), rx + contentW - 14, ryy + 9, 0xFF8FA0B8);
            }
        }
        if (shown.isEmpty() && e > 0.5f) {
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Tidak ada hasil"), contentX + 8, listTop + 8 + oy, 0xFF8FA0B8);
        }

        // pager
        int pagerY = py + ph - 46;
        chip(ctx, contentX, pagerY + oy, 40, 18, "<",
                mouseX >= contentX && mouseX <= contentX + 40 && mouseY >= pagerY && mouseY <= pagerY + 18, acc, a);
        chip(ctx, contentX + 44, pagerY + oy, 40, 18, ">",
                mouseX >= contentX + 44 && mouseX <= contentX + 84 && mouseY >= pagerY && mouseY <= pagerY + 18, acc, a);
        if (e > 0.5f) {
            String info = "Hal " + (page + 1) + "/" + pages() + "  (" + shown.size() + ")";
            ctx.drawTextWithShadow(this.textRenderer, Text.literal(info), contentX + 92, pagerY + 5 + oy, 0xFFAAB4C6);
        }

        // footer: now playing
        ctx.fill(px, y0 + ph - 22, px + pw, y0 + ph, c(a, 0x07080D));
        ctx.fill(px, y0 + ph - 22, px + pw, y0 + ph - 21, c(a, lerpRgb(0x0E0E16, acc, 0.35f)));
        if (e > 0.5f) {
            boolean playing = Audio.isPlaying();
            int barBase = y0 + ph - 6;
            for (int i = 0; i < 4; i++) {
                int bh = playing ? 2 + (int) ((Math.sin(now / 1.2e8 * (1.0 + i * 0.37) + i * 1.9) + 1.0) * 3.5) : 2;
                ctx.fill(px + 10 + i * 4, barBase - bh, px + 13 + i * 4, barBase, c(a, playing ? acc : 0x3B4252));
            }
            String left = playing ? Audio.currentTitle : "Tidak memutar";
            ctx.drawTextWithShadow(this.textRenderer, Text.literal(trimTo(left, pw / 2 - 40)), px + 30, y0 + ph - 15,
                    playing ? 0xFF6BFF9A : 0xFF8A93A6);
            String right = query.isEmpty() ? CATS[cat] : "Cari: " + query;
            right = trimTo(right, pw / 2 - 20);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal(right),
                    px + pw - 10 - this.textRenderer.getWidth(right), y0 + ph - 15, 0xFFAAB4C6);
        }
    }

    @Override
    public void removed() {
        Config.save();
    }
}
