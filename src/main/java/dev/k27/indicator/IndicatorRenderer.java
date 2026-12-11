package dev.k27.indicator;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.config.K27Config;
import dev.k27.core.Note;
import dev.k27.core.Spacing;
import dev.k27.core.TradeTracker;
import dev.k27.gui.EditorScreen;
import dev.k27.render.Gfx;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.Iterator;

/**
 * HUD 렌더링. 각 레인은 (앵커+오프셋)으로 계산한 좌표로 이동/배율을 적용한 뒤
 * 로컬 좌표 (0,0)을 좌상단으로 그린다.
 */
public final class IndicatorRenderer {
    private IndicatorRenderer() {}

    /** 현재 GUI 스케일 기준 화면 크기 (HUD 그리는 시점의 투영행렬에서 읽음 → 매핑 이름과 무관) */
    public static float screenW = 427f, screenH = 240f;
    private static final FloatBuffer PROJ = BufferUtils.createFloatBuffer(16);

    private static void readScreenSize() {
        PROJ.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJ);
        float m0 = PROJ.get(0), m5 = PROJ.get(5);
        // GUI 투영: ortho(0, w, h, 0, ...) → m0 = 2/w, m5 = -2/h
        if (m0 > 0f && m5 < 0f) {
            float w = 2f / m0, h = -2f / m5;
            if (w >= 100f && w <= 8192f && h >= 100f && h <= 8192f) { screenW = w; screenH = h; }
        }
    }

    public static void renderAll(long now) {
        K27Config c = K27Mod.config;
        if (c == null || Mc.hudHidden()) return;
        boolean editor = Mc.get().currentScreen instanceof EditorScreen;
        if (!c.hudEnabled && !editor) return;
        readScreenSize();
        for (Indicator ind : c.indicators) {
            if (!ind.enabled) continue;
            if (!editor && ind.idleHideSec > 0 && isIdle(ind, now)) continue;
            ind.layout(screenW, screenH);
            GL11.glPushMatrix();
            GL11.glTranslatef(ind.rx, ind.ry, 0f);
            GL11.glScalef(ind.s(), ind.s(), 1f);
            if (ind.kind == Indicator.Kind.TRADE) renderTrade(ind, now, editor);
            else render(ind, now);
            GL11.glPopMatrix();
        }
    }

    private static boolean isIdle(Indicator ind, long now) {
        long limit = ind.idleHideSec * 1_000_000_000L;
        if (ind.kind == Indicator.Kind.TRADE) return now - TradeTracker.lastEventNanos > limit;
        return ind.entries.isEmpty() && now - ind.lastHitNanos > limit;
    }

    /** 인디케이터 전체 불투명도 적용 */
    private static int ap(Indicator ind, int argb) {
        return ind.opacity >= 100 ? argb : Gfx.mulAlpha(argb, ind.opacity / 100f);
    }

    private static void render(Indicator ind, long now) {
        drawBar(ind);
        if (ind.predictBand) drawBand(ind);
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

    // ------------------------------------------------------------ 바 (스타일별, 로컬 좌표)
    private static void drawBar(Indicator ind) {
        int w = ind.barW(), h = ind.h();
        switch (ind.style) {
            case XP_BAR: {
                // 마크 경험치바 느낌: 검은 테두리 + 어두운 빈 바 + 위/아래 음영
                int line = ap(ind, 0xFF000000);
                Gfx.rect(-1, -1, w + 1, 0, line);
                Gfx.rect(-1, h, w + 1, h + 1, line);
                Gfx.rect(-1, 0, 0, h, line);
                Gfx.rect(w, 0, w + 1, h, line);
                Gfx.rect(0, 0, w, h, ap(ind, 0xFF3B3B3B));
                if (ind.horizontal() ? h >= 3 : w >= 3) {
                    if (ind.horizontal()) {
                        Gfx.rect(0, 0, w, 1, ap(ind, 0xFF5A5A5A));
                        Gfx.rect(0, h - 1, w, h, ap(ind, 0xFF2A2A2A));
                    } else {
                        Gfx.rect(0, 0, 1, h, ap(ind, 0xFF5A5A5A));
                        Gfx.rect(w - 1, 0, w, h, ap(ind, 0xFF2A2A2A));
                    }
                }
                break;
            }
            case ONECONFIG:
                Gfx.roundRect(0, 0, w, h, ind.cornerRadius, ap(ind, ind.barColor));
                break;
            default: // CLASSIC
                Gfx.rect(0, 0, w, h, ap(ind, ind.barColor));
                break;
        }
    }

    // ------------------------------------------------------------ 노트
    /** 노트의 "출발 쪽" 모서리 좌표 (진행 방향 축, 로컬) */
    private static float along(Indicator ind, float off) {
        switch (ind.direction) {
            case RIGHT: return off;
            case LEFT:  return ind.length - off;
            case DOWN:  return off;
            default:    return ind.length - off;
        }
    }

    private static int noteColor(Indicator ind, Note n) {
        if (n.type == Note.Type.TAKEN) return ind.takenColor;
        if (n.critical) return ind.critColor;
        if (n.sprint && ind.sprintMode == Indicator.SprintMode.COLOR) return ind.sprintColor;
        return ind.dealtColor;
    }

    /** 스타일에 맞는 채워진 블록 (노트, 게이지 채움 공용) */
    private static void drawBlock(Indicator ind, float x0, float y0, float x1, float y1, int col) {
        switch (ind.style) {
            case XP_BAR:
                // 경험치바의 채워진 부분처럼 위쪽은 밝게, 아래쪽은 어둡게
                if (ind.horizontal() && y1 - y0 >= 3) {
                    Gfx.rect(x0, y0, x1, y0 + 1, Gfx.mix(col, 0xFFFFFF, 0.45f));
                    Gfx.rect(x0, y0 + 1, x1, y1 - 1, col);
                    Gfx.rect(x0, y1 - 1, x1, y1, Gfx.mix(col, 0x000000, 0.35f));
                } else if (!ind.horizontal() && x1 - x0 >= 3) {
                    Gfx.rect(x0, y0, x0 + 1, y1, Gfx.mix(col, 0xFFFFFF, 0.45f));
                    Gfx.rect(x0 + 1, y0, x1 - 1, y1, col);
                    Gfx.rect(x1 - 1, y0, x1, y1, Gfx.mix(col, 0x000000, 0.35f));
                } else {
                    Gfx.rect(x0, y0, x1, y1, col);
                }
                break;
            case ONECONFIG:
                Gfx.roundRect(x0, y0, x1 - x0, y1 - y0, ind.cornerRadius, col);
                break;
            default:
                Gfx.rect(x0, y0, x1, y1, col);
                break;
        }
    }

    private static void drawNote(Indicator ind, Indicator.Entry e, float p) {
        float fade = ind.fadeOut ? 1f - Math.max(0f, (p - 0.8f) / 0.2f) : 1f;
        int col = ap(ind, Gfx.mulAlpha(noteColor(ind, e.note), fade));
        float ns = ind.noteSize;
        float a = along(ind, p * (ind.length - ns));
        float x0, y0, x1, y1;
        switch (ind.direction) {
            case RIGHT: x0 = a;      x1 = a + ns; y0 = 0; y1 = ind.thickness; break;
            case LEFT:  x0 = a - ns; x1 = a;      y0 = 0; y1 = ind.thickness; break;
            case DOWN:  y0 = a;      y1 = a + ns; x0 = 0; x1 = ind.thickness; break;
            default:    y0 = a - ns; y1 = a;      x0 = 0; x1 = ind.thickness; break;
        }

        drawBlock(ind, x0, y0, x1, y1, col);

        if (e.note.type == Note.Type.DEALT && e.note.sprint && ind.sprintMode == Indicator.SprintMode.MARKER) {
            drawSprintMark(ind, x0, y0, x1, y1, ap(ind, Gfx.mulAlpha(ind.sprintColor, fade)));
        }

        String label = label(ind, e);
        if (label == null) return;
        int tc = ap(ind, Gfx.mulAlpha(0xFFFFFFFF, fade));
        if (ind.horizontal()) {
            Gfx.text(label, (x0 + x1) / 2f - Gfx.textWidth(label) / 2f, -10, tc);
        } else {
            Gfx.text(label, -4 - Gfx.textWidth(label), (y0 + y1) / 2f - 4, tc);
        }
    }

    /** 스프린트 힛 표식: 노트 바로 옆(바 바깥쪽)에 2px 두께의 작은 표식 */
    private static void drawSprintMark(Indicator ind, float x0, float y0, float x1, float y1, int col) {
        float mx0, my0, mx1, my1;
        if (ind.horizontal()) {
            mx0 = x0; mx1 = Math.max(x1, x0 + 2);
            my0 = ind.thickness + 2; my1 = ind.thickness + 4;
        } else {
            mx0 = ind.thickness + 2; mx1 = ind.thickness + 4;
            my0 = y0; my1 = Math.max(y1, y0 + 2);
        }
        if (ind.style == Indicator.Style.ONECONFIG) Gfx.roundRect(mx0, my0, mx1 - mx0, my1 - my0, ind.cornerRadius, col);
        else Gfx.rect(mx0, my0, mx1, my1, col);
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

    /** 지난 힛 간격 통계(평균±표준편차)로 "다음 힛이 들어올 구간"을 음영으로 표시.
     *  최근 노트가 이 구간에 있을 때 다시 때리면 평소 리듬이 이어진다. 눈금과 같은 좌표계라 고정되어 있다. */
    private static void drawBand(Indicator ind) {
        boolean opp = ind.source == Indicator.Source.TAKEN;
        double mean = opp ? TradeTracker.oppMean : TradeTracker.mineMean;
        double sd = opp ? TradeTracker.oppSd : TradeTracker.mineSd;
        if (Double.isNaN(mean)) return;
        double spread = Math.max(sd, 0.5) + 0.5;
        // 지연 보정 ON: 노트는 서버 확인 시각에 생기므로, "클릭 타이밍"은 핑(스윙→확인 지연)만큼 앞당겨 표시
        double rtt = !opp && TradeTracker.compActive() ? TradeTracker.rttTicks() : 0;
        double t0 = Math.max(0, mean - spread - rtt), t1 = Math.min(mean + spread - rtt, ind.scrollMs / 50.0);
        if (t1 <= 0 || t0 * 50 >= ind.scrollMs) return;
        float span = ind.length - ind.noteSize;
        float a0 = along(ind, (float) (t0 * 50 / ind.scrollMs) * span);
        float a1 = along(ind, (float) (t1 * 50 / ind.scrollMs) * span);
        float lo = Math.min(a0, a1), hi = Math.max(a0, a1);
        if (hi - lo < 2) hi = lo + 2;
        int col = ap(ind, 0x4055FF99);
        if (ind.horizontal()) Gfx.rect(lo, 0, hi, ind.thickness, col);
        else Gfx.rect(0, lo, ind.thickness, hi, col);
    }

    // ------------------------------------------------------------ 트레이드 우세 게이지
    private static void renderTrade(Indicator ind, long now, boolean editor) {
        double g, mom, pm, po, dist;
        if (editor) {
            double[] v = TradeTracker.preview(now);
            g = v[0]; mom = v[1]; pm = v[2]; po = v[3]; dist = v[4];
        } else {
            g = TradeTracker.gauge; mom = TradeTracker.momentum; pm = TradeTracker.pMine; po = TradeTracker.pOpp;
            dist = TradeTracker.inFight ? Spacing.dist : Double.NaN;
        }
        // 틱(20Hz) 단위 값을 프레임마다 부드럽게 따라가도록 보간
        float dt = ind.shownNanos == 0 ? 1f : Math.min(0.25f, (now - ind.shownNanos) / 1e9f);
        ind.shownNanos = now;
        float spd = Math.max(0.5f, ind.tradeSpeedPct / 100f);
        ind.shownGauge += ((float) g - ind.shownGauge) * (1f - (float) Math.exp(-dt * spd / 0.08f));

        drawBar(ind);
        int w = ind.barW(), h = ind.h();
        float half = w / 2f;
        float fill = Math.max(-1f, Math.min(1f, ind.shownGauge)) * (half - 1);
        if (fill > 0.5f) drawBlock(ind, half, 0, half + fill, h, ap(ind, ind.dealtColor));
        else if (fill < -0.5f) drawBlock(ind, half + fill, 0, half, h, ap(ind, ind.takenColor));
        Gfx.rect(half, 0, half + 1, h, ap(ind, 0xAAFFFFFF)); // 중앙(동등) 표시

        float tx = w + 5, ty = (h - 8) / 2f;
        if (ind.tradeShowArrow) {
            int dir = mom > 0.15 ? 1 : (mom < -0.15 ? -1 : 0);
            int col = dir > 0 ? ind.dealtColor : (dir < 0 ? ind.takenColor : 0xFF9A9AB4);
            drawArrow(tx, h / 2f, dir, ap(ind, col));
            tx += 9;
        }
        if (ind.tradeShowProb) {
            String a = Double.isNaN(pm) ? "--" : Math.round(pm * 100) + "%";
            Gfx.text(a, tx, ty, ap(ind, Double.isNaN(pm) ? 0x99FFFFFF : ind.dealtColor));
            tx += Gfx.textWidth(a) + 4;
            if (!Double.isNaN(po)) {
                String b = Math.round(po * 100) + "%";
                Gfx.text(b, tx, ty, ap(ind, ind.takenColor));
                tx += Gfx.textWidth(b) + 4;
            }
        }
        if (ind.tradeShowDist) {
            String d = Double.isNaN(dist) ? "--" : (Math.round(dist * 10) / 10.0) + "m";
            Gfx.text(d, tx, ty, ap(ind, 0xFFC8C8D8));
        }
    }

    /** 5x3 px 화살표: dir > 0 위, < 0 아래, 0 가로선 */
    private static void drawArrow(float x, float cy, int dir, int col) {
        if (dir == 0) { Gfx.rect(x, cy - 0.5f, x + 5, cy + 0.5f, col); return; }
        for (int r = 0; r < 3; r++) {
            if (dir > 0) Gfx.rect(x + 2 - r, cy - 3 + r, x + 3 + r, cy - 2 + r, col);
            else Gfx.rect(x + r, cy - 3 + r, x + 5 - r, cy - 2 + r, col);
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
                Gfx.rect(lx, 0, lx + 1, ind.thickness, ap(ind, 0x55FFFFFF));
                Gfx.text(s, lx - Gfx.textWidth(s) / 2f, ind.thickness + 6, ap(ind, 0xAAFFFFFF));
            } else {
                float ly = ind.direction == Indicator.Direction.UP ? a - 1 : a;
                Gfx.rect(0, ly, ind.thickness, ly + 1, ap(ind, 0x55FFFFFF));
                Gfx.text(s, ind.thickness + 7, ly - 4, ap(ind, 0xAAFFFFFF));
            }
        }
    }
}
