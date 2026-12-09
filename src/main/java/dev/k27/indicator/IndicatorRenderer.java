package dev.k27.indicator;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.core.Note;
import dev.k27.render.Gfx;

import java.util.Iterator;

public final class IndicatorRenderer {
    private IndicatorRenderer() {}

    public static void renderAll(long nowNanos) {
        if (K27Mod.config == null || Mc.hudHidden()) return;
        for (Indicator ind : K27Mod.config.indicators) {
            if (ind.enabled) render(ind, nowNanos);
        }
    }

    private static void render(Indicator ind, long now) {
        Gfx.rect(ind.x, ind.y, ind.x + ind.w(), ind.y + ind.h(), ind.barColor);
        if (ind.ruler) drawRuler(ind);

        long dur = ind.scrollMs * 1_000_000L;
        Iterator<Indicator.Entry> it = ind.entries.iterator();
        while (it.hasNext()) {
            Indicator.Entry e = it.next();
            long age = now - e.note.spawnNanos;
            if (age >= dur) { it.remove(); continue; }   // 바 끝에 도달 → 제거
            drawNote(ind, e, age / (float) dur);
        }
    }

    /** 노트의 "출발 쪽" 모서리 좌표 (진행 방향 축) */
    private static float along(Indicator ind, float off) {
        switch (ind.direction) {
            case RIGHT: return ind.x + off;
            case LEFT:  return ind.x + ind.length - off;
            case DOWN:  return ind.y + off;
            default:    return ind.y + ind.length - off;
        }
    }

    private static int noteColor(Indicator ind, Note n) {
        if (n.type == Note.Type.TAKEN) return ind.takenColor;
        return n.critical ? ind.critColor : ind.dealtColor;
    }

    private static void drawNote(Indicator ind, Indicator.Entry e, float p) {
        float fade = ind.fadeOut ? 1f - Math.max(0f, (p - 0.8f) / 0.2f) : 1f;
        int col = Gfx.mulAlpha(noteColor(ind, e.note), fade);
        float ns = ind.noteSize;
        float a = along(ind, p * (ind.length - ns));
        float x0, y0, x1, y1;
        switch (ind.direction) {
            case RIGHT: x0 = a;      x1 = a + ns; y0 = ind.y; y1 = ind.y + ind.thickness; break;
            case LEFT:  x0 = a - ns; x1 = a;      y0 = ind.y; y1 = ind.y + ind.thickness; break;
            case DOWN:  y0 = a;      y1 = a + ns; x0 = ind.x; x1 = ind.x + ind.thickness; break;
            default:    y0 = a - ns; y1 = a;      x0 = ind.x; x1 = ind.x + ind.thickness; break;
        }
        Gfx.rect(x0, y0, x1, y1, col);

        String label = label(ind, e);
        if (label == null) return;
        int tc = Gfx.mulAlpha(0xFFFFFFFF, fade);
        if (ind.horizontal()) {
            Gfx.text(label, (x0 + x1) / 2f - Gfx.textWidth(label) / 2f, ind.y - 10, tc);
        } else {
            Gfx.text(label, ind.x - 4 - Gfx.textWidth(label), (y0 + y1) / 2f - 4, tc);
        }
    }

    private static String label(Indicator ind, Indicator.Entry e) {
        switch (ind.labelMode) {
            case DELTA:
                return e.delta < 0 ? null : e.delta + "t";
            case LATENCY:
                if (e.note.type != Note.Type.DEALT || e.note.latencyTicks < 0) return null;
                return e.note.latencyTicks + "t";
            case CUSTOM:
                return ind.customLabel.isEmpty() ? null : ind.customLabel;
            default:
                return null;
        }
    }

    /** 0t, 5t, 10t ... 눈금: 노트가 해당 선에 닿으면 그만큼의 틱이 지난 것 */
    private static void drawRuler(Indicator ind) {
        int every = Math.max(1, ind.rulerEveryTicks);
        for (int t = 0; t * 50 <= ind.scrollMs; t += every) {
            float p = t * 50f / ind.scrollMs;
            float a = along(ind, p * (ind.length - ind.noteSize));
            String s = t + "t";
            if (ind.horizontal()) {
                float lx = ind.direction == Indicator.Direction.LEFT ? a - 1 : a;
                Gfx.rect(lx, ind.y, lx + 1, ind.y + ind.thickness, 0x55FFFFFF);
                Gfx.text(s, lx - Gfx.textWidth(s) / 2f, ind.y + ind.thickness + 2, 0xAAFFFFFF);
            } else {
                float ly = ind.direction == Indicator.Direction.UP ? a - 1 : a;
                Gfx.rect(ind.x, ly, ind.x + ind.thickness, ly + 1, 0x55FFFFFF);
                Gfx.text(s, ind.x + ind.thickness + 3, ly - 4, 0xAAFFFFFF);
            }
        }
    }
}
