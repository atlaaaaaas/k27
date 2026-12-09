package dev.k27.gui;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.config.K27Config;
import dev.k27.core.HitTracker;
import dev.k27.core.Note;
import dev.k27.indicator.Indicator;
import dev.k27.render.Gfx;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 인디케이터 GUI 편집기.
 *  - 레인을 드래그해서 이동, 방향키로 1px(Shift 10px) 미세 이동
 *  - 오른쪽 패널: 행의 왼쪽 절반 클릭 = 값 감소/이전, 오른쪽 절반 클릭 = 값 증가/다음
 *  - 편집 중에는 데모 힛이 자동으로 생성되어 실제 모습을 미리 볼 수 있음
 * 위젯은 직접 그려서 Minecraft 버튼 API 의존을 줄였음.
 */
public class EditorScreen extends Screen {
    private static final int PANEL_W = 156, ROW_H = 12, ROWS_Y = 36;
    private static final int[] PALETTE = {
        0xFF55FF55, 0xFFFF5555, 0xFF55AAFF, 0xFFFFAA00, 0xFFFFFF55, 0xFFFF55FF, 0xFFFFFFFF
    };

    private static final class Prop {
        final String name;
        final Function<Indicator, String> get;
        final BiConsumer<Indicator, Integer> adj;
        Prop(String n, Function<Indicator, String> g, BiConsumer<Indicator, Integer> a) { name = n; get = g; adj = a; }
    }

    private final List<Prop> props = new ArrayList<Prop>();
    private final List<Prop> globals = new ArrayList<Prop>();
    private final Random rnd = new Random();

    private Indicator selected;
    private boolean dragging, editingText;
    private int dragDX, dragDY;
    private long lastDemo;

    public EditorScreen() {
        props.add(new Prop("Enabled", i -> i.enabled ? "ON" : "OFF", (i, d) -> i.enabled = !i.enabled));
        props.add(new Prop("Source", i -> i.source.name(), (i, d) -> i.source = cycle(i.source, d)));
        props.add(new Prop("Direction", i -> i.direction.name(), (i, d) -> i.direction = cycle(i.direction, d)));
        props.add(new Prop("Length", i -> "" + i.length, (i, d) -> i.length = clamp(i.length + d * 10, 20, 600)));
        props.add(new Prop("Thickness", i -> "" + i.thickness, (i, d) -> i.thickness = clamp(i.thickness + d * 2, 4, 80)));
        props.add(new Prop("Note size", i -> "" + i.noteSize, (i, d) -> i.noteSize = clamp(i.noteSize + d, 1, 40)));
        props.add(new Prop("Scroll ms", i -> "" + i.scrollMs, (i, d) -> i.scrollMs = clamp(i.scrollMs + d * 100, 200, 5000)));
        props.add(new Prop("Fade out", i -> i.fadeOut ? "ON" : "OFF", (i, d) -> i.fadeOut = !i.fadeOut));
        props.add(new Prop("Dealt color", i -> hex(i.dealtColor), (i, d) -> i.dealtColor = nextColor(i.dealtColor, d)));
        props.add(new Prop("Crit color", i -> hex(i.critColor), (i, d) -> i.critColor = nextColor(i.critColor, d)));
        props.add(new Prop("Taken color", i -> hex(i.takenColor), (i, d) -> i.takenColor = nextColor(i.takenColor, d)));
        props.add(new Prop("Tick label", i -> i.labelMode.name(), (i, d) -> i.labelMode = cycle(i.labelMode, d)));
        props.add(new Prop("Custom text",
            i -> editingText ? i.customLabel + "_" : (i.customLabel.isEmpty() ? "(click)" : i.customLabel),
            (i, d) -> editingText = true));
        props.add(new Prop("Tick ruler", i -> i.ruler ? "ON" : "OFF", (i, d) -> i.ruler = !i.ruler));
        props.add(new Prop("Ruler every", i -> i.rulerEveryTicks + "t", (i, d) -> i.rulerEveryTicks = clamp(i.rulerEveryTicks + d, 1, 20)));

        globals.add(new Prop("Reg timeout", i -> cfg().confirmTimeoutTicks + "t",
            (i, d) -> cfg().confirmTimeoutTicks = clamp(cfg().confirmTimeoutTicks + d, 2, 40)));
    }

    private static K27Config cfg() { return K27Mod.config; }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }

    private static <E extends Enum<E>> E cycle(E e, int dir) {
        E[] v = e.getDeclaringClass().getEnumConstants();
        return v[(e.ordinal() + (dir < 0 ? -1 : 1) + v.length) % v.length];
    }

    private static int nextColor(int cur, int dir) {
        int idx = 0;
        for (int k = 0; k < PALETTE.length; k++) if (PALETTE[k] == cur) idx = k;
        return PALETTE[(idx + (dir < 0 ? -1 : 1) + PALETTE.length) % PALETTE.length];
    }

    private int panelX() { return width - PANEL_W - 4; }

    // ---------------------------------------------------------------- render
    @Override
    public void render(int mx, int my, float partial) {
        Gfx.rect(0, 0, width, height, 0x55000000);
        spawnDemo();

        for (Indicator i : cfg().indicators) {
            boolean sel = i == selected;
            Gfx.outline(i.x - 2, i.y - 2, i.w() + 4, i.h() + 4, sel ? 0xFFFFFF55 : 0x55FFFFFF);
            Gfx.text(i.name, i.x, i.y - 13 - (i.labelMode != Indicator.LabelMode.NONE && i.horizontal() ? 10 : 0), sel ? 0xFFFFFF55 : 0x99FFFFFF);
        }

        int px = panelX();
        Gfx.rect(px, 4, px + PANEL_W, height - 4, 0xCC101018);
        Gfx.outline(px, 4, PANEL_W, height - 8, 0xFF3A3A55);
        Gfx.text("k27  editor", px + 6, 8, 0xFFFFFFFF);

        // [+ Add] [Delete]
        Gfx.rect(px + 4, 20, px + PANEL_W / 2 - 2, 32, 0xFF2D4A2D);
        Gfx.text("+ Add", px + 8, 22, 0xFFFFFFFF);
        Gfx.rect(px + PANEL_W / 2 + 2, 20, px + PANEL_W - 4, 32, 0xFF4A2D2D);
        Gfx.text("Delete", px + PANEL_W / 2 + 6, 22, 0xFFFFFFFF);

        int y = ROWS_Y;
        if (selected != null) {
            for (Prop p : props) { drawRow(px, y, p, selected, my); y += ROW_H; }
        } else {
            Gfx.text("Click a lane to edit", px + 8, y + 2, 0x99FFFFFF);
            y += ROW_H;
        }
        y += 10;
        Gfx.text("Global", px + 6, y, 0xFFAAAAFF);
        y += 11;
        for (Prop p : globals) { drawRow(px, y, p, selected, my); y += ROW_H; }

        Gfx.text("Shift+Caps Lock: editor | drag: move | arrows: nudge (Shift=10) | ESC: close", 6, height - 12, 0x99FFFFFF);
    }

    private void drawRow(int px, int y, Prop p, Indicator ind, int my) {
        if (my >= y && my < y + ROW_H) Gfx.rect(px + 2, y, px + PANEL_W - 2, y + ROW_H, 0x33FFFFFF);
        Gfx.text("<", px + 5, y + 2, 0x88FFFFFF);
        Gfx.text(">", px + PANEL_W - 11, y + 2, 0x88FFFFFF);
        Gfx.text(p.name + ": " + p.get.apply(ind), px + 15, y + 2, 0xFFFFFFFF);
    }

    private void spawnDemo() {
        long now = System.nanoTime();
        if (now - lastDemo < 450_000_000L) return;
        lastDemo = now;
        boolean dealt = rnd.nextBoolean();
        Note n = new Note(dealt ? Note.Type.DEALT : Note.Type.TAKEN, dealt && rnd.nextInt(4) == 0);
        if (dealt) n.latencyTicks = 1 + rnd.nextInt(3);
        HitTracker.dispatch(n);
    }

    // ----------------------------------------------------------------- input
    @Override
    public void mouseClicked(int mx, int my, int button) {
        editingText = false;
        int px = panelX();
        if (mx >= px) { clickPanel(mx, my, px); return; }

        selected = null;
        List<Indicator> l = cfg().indicators;
        for (int k = l.size() - 1; k >= 0; k--) {
            Indicator i = l.get(k);
            if (mx >= i.x - 3 && mx < i.x + i.w() + 3 && my >= i.y - 3 && my < i.y + i.h() + 3) {
                selected = i; dragging = true; dragDX = mx - i.x; dragDY = my - i.y;
                break;
            }
        }
    }

    private void clickPanel(int mx, int my, int px) {
        int dir = mx < px + PANEL_W / 2 ? -1 : 1;
        if (my >= 20 && my < 32) {
            if (dir < 0) {
                Indicator n = new Indicator();
                n.name = "Lane " + (cfg().indicators.size() + 1);
                n.x = 40; n.y = 130 + 20 * cfg().indicators.size();
                cfg().indicators.add(n);
                selected = n;
            } else if (selected != null) {
                cfg().indicators.remove(selected);
                selected = null;
            }
            cfg().save();
            return;
        }
        int y = ROWS_Y;
        if (selected != null) {
            for (Prop p : props) {
                if (my >= y && my < y + ROW_H) { p.adj.accept(selected, dir); cfg().save(); return; }
                y += ROW_H;
            }
        } else {
            y += ROW_H;
        }
        y += 21;
        for (Prop p : globals) {
            if (my >= y && my < y + ROW_H) { p.adj.accept(selected, dir); cfg().save(); return; }
            y += ROW_H;
        }
    }

    @Override
    public void mouseDragged(int mx, int my, int button, long time) {
        if (dragging && selected != null) {
            selected.x = Math.max(0, mx - dragDX);
            selected.y = Math.max(0, my - dragDY);
        }
    }

    @Override
    public void mouseReleased(int mx, int my, int button) {
        if (dragging) { dragging = false; cfg().save(); }
    }

    @Override
    public void keyPressed(char c, int code) {
        if (editingText && selected != null) {
            String s = selected.customLabel;
            if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_ESCAPE) { editingText = false; cfg().save(); }
            else if (code == Keyboard.KEY_BACK) { if (!s.isEmpty()) selected.customLabel = s.substring(0, s.length() - 1); }
            else if (c >= 32 && c != 127 && s.length() < 16) selected.customLabel = s + c;
            return;
        }
        if (code == Keyboard.KEY_ESCAPE) { cfg().save(); Mc.open(null); return; }
        if (selected == null) return;
        int step = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) ? 10 : 1;
        if (code == Keyboard.KEY_LEFT) selected.x = Math.max(0, selected.x - step);
        else if (code == Keyboard.KEY_RIGHT) selected.x += step;
        else if (code == Keyboard.KEY_UP) selected.y = Math.max(0, selected.y - step);
        else if (code == Keyboard.KEY_DOWN) selected.y += step;
        else return;
        cfg().save();
    }
}
