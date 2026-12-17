package dev.k27.gui;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.config.K27Config;
import dev.k27.core.HitTracker;
import dev.k27.core.Note;
import dev.k27.core.TradeTracker;
import dev.k27.indicator.Indicator;
import dev.k27.render.Gfx;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * k27 GUI 편집기.
 *
 * 월드 위
 *   - 레인을 드래그해서 이동 (화면 가장자리/중앙/다른 레인에 스냅, Ctrl 누르면 스냅 해제)
 *   - 방향키 1px (Shift 10px), Tab 으로 다음 레인 선택, Delete 삭제, Ctrl+D 복제
 *   - Ctrl+Z 실행취소 / Ctrl+Y (또는 Ctrl+Shift+Z) 다시실행
 * 오른쪽 패널
 *   - 상단: Demo 토글, 닫기 / Add·Dup·Del / 레인 목록(체크박스=표시, 휠 스크롤)
 *   - 탭 Layout / Style / Label / Global, 휠 스크롤
 *   - 일반 행: 왼쪽 절반 = 감소/이전, 오른쪽 절반 = 증가/다음 (Shift = 10배)
 *   - 색상 행: 양 끝 화살표 = 팔레트, 가운데 클릭 = HEX 직접 입력
 *   - 마우스를 올리면 아래쪽 상태줄에 설명 표시
 */
public class EditorScreen extends Screen {
    // ---- 테마
    private static final int C_PANEL = 0xEE12121A, C_BORDER = 0xFF2C2C44, C_ACCENT = 0xFF5AA9FF;
    private static final int C_TEXT = 0xFFE8E8F2, C_DIM = 0xFF9A9AB4, C_FIELD = 0xFF0B0B12;
    private static final int C_BTN = 0xFF26263A, C_BTN_HOVER = 0xFF38385E;
    private static final int C_ON = 0xFF6BE675, C_OFF = 0xFFE66B6B;

    // ---- 레이아웃
    private static final int PANEL_W = 176, ROW_H = 13, LANE_ROWS = 3, SNAP = 4;
    private static final int LIST_Y = 55, TABS_Y = 98, ROWS_TOP = 115;
    private static final int BTN_W = (PANEL_W - 8 - 6) / 3, BTN_W4 = (PANEL_W - 8 - 9) / 4;
    private static final String[] TABS = { "Layout", "Style", "Label", "Global" };

    private static final int[] PALETTE = {
        0xFF55FF55, 0xFFFF5555, 0xFF55AAFF, 0xFFFFAA00, 0xFFFFFF55, 0xFFFF55FF, 0xFFFFFFFF
    };
    private static final int[] BAR_PALETTE = {
        0x000000, 0x202020, 0x404040, 0x0A1A33, 0x331A0A, 0x1A331A, 0xFFFFFF
    };

    private enum Kind { HEADER, NORMAL, NUMBER, COLOR, TEXT, ACTION }
    /** 이 행이 어느 종류의 항목(레인/트레이드 게이지)에 표시되는지 */
    private enum Target { BOTH, LANE, TRADE, SPEED, ADVISOR }
    private enum Edit { NONE, NAME, LABEL, DEALT, CRIT, SPRINT, TAKEN, BAR, NUMBER }

    private static final class Prop {
        final int page;
        final String name, tip;
        final Kind kind;
        final Edit edit;
        final Function<Indicator, String> get;
        final BiConsumer<Indicator, Integer> adj;
        final ToIntFunction<Indicator> color;
        Target tgt = Target.BOTH;
        // NUMBER 행: 직접 입력 가능한 정수
        int min, max, step, decimals;
        String unit = "", zeroText;
        ToIntFunction<Indicator> getI;
        BiConsumer<Indicator, Integer> setI;

        Prop only(Target t) { this.tgt = t; return this; }
        Prop zero(String t) { this.zeroText = t; return this; }
        /** 값을 10^d 배 한 정수로 저장하고 소수 d 자리로 표시/입력 */
        Prop dec(int d) { this.decimals = d; return this; }

        Prop(int page, String name, String tip, Kind kind, Edit edit, Function<Indicator, String> get,
             BiConsumer<Indicator, Integer> adj, ToIntFunction<Indicator> color) {
            this.page = page; this.name = name; this.tip = tip; this.kind = kind; this.edit = edit;
            this.get = get; this.adj = adj; this.color = color;
        }
    }

    private final List<Prop> props = new ArrayList<Prop>();
    private final Random rnd = new Random();
    private final ArrayDeque<String> undo = new ArrayDeque<String>();
    private final ArrayDeque<String> redo = new ArrayDeque<String>();

    private Indicator selected;
    private int page, propScroll, laneScroll;
    private boolean dragging, dragPushed, demo = true, confirmReset;
    private float dragDX, dragDY, guideX = Float.NaN, guideY = Float.NaN;
    private Edit edit = Edit.NONE;
    private Prop numProp;
    /** 숫자 입력 직후(아직 아무것도 안 쳤을 때): 첫 입력이 기존 값을 대체한다 */
    private boolean numFresh;
    private String buf = "", hoverTip = null;
    private long lastDemo, lastNudge;

    public EditorScreen() {
        // ================= Layout =================
        header(0, "General");
        text(0, "Name", Edit.NAME, "Name (shown only in this editor)", i -> i.name);
        row(0, "Enabled", "Show or hide this item", i -> i.enabled ? "ON" : "OFF", (i, d) -> i.enabled = !i.enabled);
        header(0, "Position");
        row(0, "Anchor", "Screen point the offset is measured from - keeps it in place when GUI scale changes",
            i -> i.anchor.name(), (i, d) -> changeAnchor(i, d));
        num(0, "X offset", "Horizontal offset from the anchor (Shift = x10)", -4000, 4000, 1, "", i -> i.x, (i, v) -> i.x = v);
        num(0, "Y offset", "Vertical offset from the anchor (Shift = x10)", -4000, 4000, 1, "", i -> i.y, (i, v) -> i.y = v);
        header(0, "Size");
        num(0, "Length", "Bar length in GUI pixels", 20, 600, 10, "", i -> i.length, (i, v) -> i.length = v);
        num(0, "Thickness", "Bar thickness (XP_BAR looks best at 5)", 3, 80, 1, "", i -> i.thickness, (i, v) -> i.thickness = v);
        num(0, "Note size", "Length of one note along the travel direction", 1, 40, 1, "", i -> i.noteSize, (i, v) -> i.noteSize = v)
            .only(Target.LANE);
        num(0, "Scale", "Scales everything (bar, notes, labels)", 50, 300, 10, "%", i -> i.scalePct, (i, v) -> i.scalePct = v);
        header(0, "Behavior");
        row(0, "Source", "Which hits appear: DEALT, TAKEN or BOTH", i -> i.source.name(), (i, d) -> i.source = cycle(i.source, d))
            .only(Target.LANE);
        row(0, "Direction", "Rotate in 90 degree steps (or use the Rotate button / R). Lanes: the way notes travel. Gauge and speedometer: the side the fill grows to, where the text sits",
            i -> i.direction.name(), (i, d) -> rotateItem(i, d > 0));
        num(0, "Scroll ms", "Time a note needs to cross the whole bar (Shift = x10)", 200, 5000, 100, "ms", i -> i.scrollMs, (i, v) -> i.scrollMs = v)
            .only(Target.LANE);
        num(0, "Idle hide", "Hide after N seconds without hits (OFF = always visible)", 0, 30, 1, "s", i -> i.idleHideSec, (i, v) -> i.idleHideSec = v)
            .zero("OFF");

        // ================= Style =================
        header(1, "Look");
        row(1, "Style", "XP_BAR: Minecraft XP bar  |  CLASSIC: flat bar  |  ONECONFIG: rounded translucent",
            i -> i.style.name(), (i, d) -> i.style = cycle(i.style, d));
        num(1, "Opacity", "Opacity of the whole item", 10, 100, 10, "%", i -> i.opacity, (i, v) -> i.opacity = v);
        num(1, "Corner radius", "Corner rounding (ONECONFIG only)", 0, 8, 1, "", i -> i.cornerRadius, (i, v) -> i.cornerRadius = v);
        row(1, "Fade out", "Notes fade out near the end of the bar", i -> i.fadeOut ? "ON" : "OFF", (i, d) -> i.fadeOut = !i.fadeOut)
            .only(Target.LANE);
        color(1, "Bar color", Edit.BAR, "Bar background color (CLASSIC / ONECONFIG)", i -> i.barColor & 0xFFFFFF,
            (i, d) -> i.barColor = (i.barColor & 0xFF000000) | nextFrom(BAR_PALETTE, i.barColor & 0xFFFFFF, d));
        num(1, "Bar alpha", "Bar background transparency (CLASSIC / ONECONFIG)", 0, 100, 5, "%",
            i -> Math.round((i.barColor >>> 24) * 100f / 255f),
            (i, v) -> i.barColor = (Math.round(v * 255f / 100f) << 24) | (i.barColor & 0xFFFFFF));
        header(1, "Note colors").only(Target.LANE);
        color(1, "Dealt color", Edit.DEALT, "Color of hits you land", i -> i.dealtColor & 0xFFFFFF,
            (i, d) -> i.dealtColor = 0xFF000000 | nextFrom(PALETTE, i.dealtColor & 0xFFFFFF, d)).only(Target.LANE);
        color(1, "Crit color", Edit.CRIT, "Color of critical hits you land", i -> i.critColor & 0xFFFFFF,
            (i, d) -> i.critColor = 0xFF000000 | nextFrom(PALETTE, i.critColor & 0xFFFFFF, d)).only(Target.LANE);
        color(1, "Taken color", Edit.TAKEN, "Color of hits you take", i -> i.takenColor & 0xFFFFFF,
            (i, d) -> i.takenColor = 0xFF000000 | nextFrom(PALETTE, i.takenColor & 0xFFFFFF, d)).only(Target.LANE);
        header(1, "Sprint hits").only(Target.LANE);
        row(1, "Sprint mark", "Mark hits landed while sprinting (extra knockback). MARKER = small tick below the bar, COLOR = recolor the note (crit wins)",
            i -> i.sprintMode.name(), (i, d) -> i.sprintMode = cycle(i.sprintMode, d)).only(Target.LANE);
        color(1, "Sprint color", Edit.SPRINT, "Color of the sprint marker / sprint-hit notes", i -> i.sprintColor & 0xFFFFFF,
            (i, d) -> i.sprintColor = 0xFF000000 | nextFrom(PALETTE, i.sprintColor & 0xFFFFFF, d)).only(Target.LANE);

        // ================= Label (LANE) =================
        header(2, "Note label").only(Target.LANE);
        row(2, "Tick label", "NONE | DELTA = ticks since previous hit | LATENCY = swing to server confirm | CUSTOM",
            i -> i.labelMode.name(), (i, d) -> i.labelMode = cycle(i.labelMode, d)).only(Target.LANE);
        text(2, "Text", Edit.LABEL, "Text used when Tick label is CUSTOM", i -> i.customLabel.isEmpty() ? "(click)" : i.customLabel)
            .only(Target.LANE);
        header(2, "Tick ruler").only(Target.LANE);
        row(2, "Tick ruler", "Tick marks on the bar: a note reaching '10t' is 10 ticks old", i -> i.ruler ? "ON" : "OFF", (i, d) -> i.ruler = !i.ruler)
            .only(Target.LANE);
        num(2, "Ruler every", "Distance between ruler marks, in ticks", 1, 20, 1, "t", i -> i.rulerEveryTicks, (i, v) -> i.rulerEveryTicks = v)
            .only(Target.LANE);
        row(2, "Predict band", "Shade the part of the bar where your previous note should be when the next hit keeps the rhythm (uses the Trade stats)",
            i -> i.predictBand ? "ON" : "OFF", (i, d) -> i.predictBand = !i.predictBand).only(Target.LANE);

        // ================= Trade (TRADE 게이지) =================
        header(2, "Detection").only(Target.TRADE);
        num(2, "Recognition", "How fast the gauge picks up changes: scales the averaging windows and the smoothing. 100% = baseline, higher = snappier (default 120%)",
            50, 300, 10, "%", i -> i.tradeSpeedPct, (i, v) -> i.tradeSpeedPct = v).only(Target.TRADE);
        num(2, "Fast window", "Short averaging window for hit rate (momentum = fast flow - slow flow)",
            500, 5000, 100, "ms", i -> i.tradeFastMs, (i, v) -> i.tradeFastMs = v).only(Target.TRADE);
        num(2, "Slow window", "Long averaging window for hit rate", 1000, 20000, 500, "ms",
            i -> i.tradeSlowMs, (i, v) -> i.tradeSlowMs = v).only(Target.TRADE);
        num(2, "Reset after", "Ticks without any hit before the fight counts as over: the gauge returns to the center and combo stats reset",
            10, 100, 5, "t", i -> i.tradeResetTicks, (i, v) -> i.tradeResetTicks = v).only(Target.TRADE);
        num(2, "Min hits", "Hit intervals needed before the combo chance is shown (fewer = neutral)",
            2, 5, 1, "", i -> i.tradeMinSamples, (i, v) -> i.tradeMinSamples = v).only(Target.TRADE);
        header(2, "Weights").only(Target.TRADE);
        num(2, "Momentum bias", "Low = steady (combo chance decides), high = quick (recent momentum decides)",
            0, 100, 10, "%", i -> i.tradeReactionPct, (i, v) -> i.tradeReactionPct = v).only(Target.TRADE);
        num(2, "Knockback", "How strongly knockback counts: it weights every hit AND adds a direct term for who sends the harder knockbacks (sprint hits, W-tap). 0 = ignore",
            0, 100, 5, "%", i -> i.tradeKbPct, (i, v) -> i.tradeKbPct = v).only(Target.TRADE);
        header(2, "Timing").only(Target.TRADE);
        row(2, "Latency comp", "Measure your own combo rhythm by swing time instead of server-confirm time (no network jitter), and shift the Predict band earlier by your ping so it shows when to CLICK",
            i -> i.tradeLatencyComp ? "ON" : "OFF", (i, d) -> i.tradeLatencyComp = !i.tradeLatencyComp).only(Target.TRADE);
        row(2, "Est. latency", "Smoothed delay between your swing and the server confirming the hit (measured from your hits, read-only)",
            i -> Math.round(TradeTracker.rttTicks() * 50) + "ms", (i, d) -> { }).only(Target.TRADE);
        header(2, "Spacing").only(Target.TRADE);
        num(2, "Spacing", "Weight of positioning: who is advancing / pushing the other back (knockback included), plus a small bonus for hits landed near max reach. 0 = ignore",
            0, 50, 5, "%", i -> i.tradeSpacingPct, (i, v) -> i.tradeSpacingPct = v).only(Target.TRADE);
        row(2, "Show distance", "Show the distance to your opponent in blocks next to the gauge", i -> i.tradeShowDist ? "ON" : "OFF",
            (i, d) -> i.tradeShowDist = !i.tradeShowDist).only(Target.TRADE);
        header(2, "Display").only(Target.TRADE);
        row(2, "Combo %", "Show the combo chance: yours, then the opponent's", i -> i.tradeShowProb ? "ON" : "OFF",
            (i, d) -> i.tradeShowProb = !i.tradeShowProb).only(Target.TRADE);
        row(2, "Arrow", "Show the momentum arrow (up = swinging your way)", i -> i.tradeShowArrow ? "ON" : "OFF",
            (i, d) -> i.tradeShowArrow = !i.tradeShowArrow).only(Target.TRADE);
        color(2, "Lead color", Edit.DEALT, "Gauge color when you are ahead", i -> i.dealtColor & 0xFFFFFF,
            (i, d) -> i.dealtColor = 0xFF000000 | nextFrom(PALETTE, i.dealtColor & 0xFFFFFF, d)).only(Target.TRADE);
        color(2, "Trail color", Edit.TAKEN, "Gauge color when you are behind", i -> i.takenColor & 0xFFFFFF,
            (i, d) -> i.takenColor = 0xFF000000 | nextFrom(PALETTE, i.takenColor & 0xFFFFFF, d)).only(Target.TRADE);

        // ================= Advisor (ADVISOR 트레이드/힛 타이밍) =================
        header(2, "Model").only(Target.ADVISOR);
        num(2, "Reach", "Attack reach measured center to center. Vanilla is 3.0 to the hitbox edge, so about 3.2 here. Lower it to play safe",
            250, 400, 5, "", i -> i.advReach, (i, v) -> i.advReach = v).dec(2).only(Target.ADVISOR);
        num(2, "Opp reaction", "Ticks the opponent needs to hit you once they can (0 = instantly, 2 = typical)",
            0, 6, 1, "t", i -> i.advOppDelay, (i, v) -> i.advOppDelay = v).only(Target.ADVISOR);
        num(2, "Resprint", "Ticks to start sprinting again after a sprint hit or releasing sprint. 1 = sprint key held, 3-4 = double-tap W",
            1, 8, 1, "t", i -> i.advResprint, (i, v) -> i.advResprint = v).only(Target.ADVISOR);
        num(2, "Horizon", "How many ticks ahead the simulation looks when comparing options (longer favors combos)",
            20, 50, 5, "t", i -> i.advHorizon, (i, v) -> i.advHorizon = v).only(Target.ADVISOR);
        row(2, "Latency comp", "Move the recommended click earlier by half your ping so the hit arrives on time (ping is measured from your own hits)",
            i -> i.advLatencyComp ? "ON" : "OFF", (i, d) -> i.advLatencyComp = !i.advLatencyComp).only(Target.ADVISOR);
        header(2, "Display").only(Target.ADVISOR);
        num(2, "Timeline span", "How many ticks the bar shows (top strip: when you can hit, bottom strip: when they can hit you)",
            10, 30, 1, "t", i -> i.advSpan, (i, v) -> i.advSpan = v).only(Target.ADVISOR);
        row(2, "Show tag", "Show FREE / TRADE / RISK / SELECT / SPACE next to the advice", i -> i.advShowTag ? "ON" : "OFF",
            (i, d) -> i.advShowTag = !i.advShowTag).only(Target.ADVISOR);
        row(2, "Show hint", "Show SPRINT / NO SPRINT / W-TAP / BACK hints", i -> i.advShowHint ? "ON" : "OFF",
            (i, d) -> i.advShowHint = !i.advShowHint).only(Target.ADVISOR);
        color(2, "My window", Edit.DEALT, "Color of the ticks where you can hit them", i -> i.dealtColor & 0xFFFFFF,
            (i, d) -> i.dealtColor = 0xFF000000 | nextFrom(PALETTE, i.dealtColor & 0xFFFFFF, d)).only(Target.ADVISOR);
        color(2, "Their window", Edit.TAKEN, "Color of the ticks where they can hit you", i -> i.takenColor & 0xFFFFFF,
            (i, d) -> i.takenColor = 0xFF000000 | nextFrom(PALETTE, i.takenColor & 0xFFFFFF, d)).only(Target.ADVISOR);
        color(2, "Click marker", Edit.SPRINT, "Color of the marker showing when to click", i -> i.sprintColor & 0xFFFFFF,
            (i, d) -> i.sprintColor = 0xFF000000 | nextFrom(PALETTE, i.sprintColor & 0xFFFFFF, d)).only(Target.ADVISOR);

        // ================= Speed (SPEED 속도계) =================
        header(2, "Velocity").only(Target.SPEED);
        row(2, "Relative", "ON: speed along the direction you are facing (strafing reads lower, walking backwards negative). OFF: raw speed in any direction",
            i -> i.speedRelative ? "ON" : "OFF", (i, d) -> i.speedRelative = !i.speedRelative).only(Target.SPEED);
        row(2, "3D (vertical)", "Include vertical movement. With Relative ON your pitch counts too, so looking down while falling reads as forward",
            i -> i.speedVertical ? "ON" : "OFF", (i, d) -> i.speedVertical = !i.speedVertical).only(Target.SPEED);
        num(2, "Speed scale", "Manual scale for speed effects, e.g. about 120% with Speed I. 100% = vanilla speeds",
            25, 400, 5, "%", i -> i.speedScalePct, (i, v) -> i.speedScalePct = v).only(Target.SPEED);
        row(2, "Smooth", "Ease the bar between ticks so it does not jitter", i -> i.speedSmooth ? "ON" : "OFF",
            (i, d) -> i.speedSmooth = !i.speedSmooth).only(Target.SPEED);
        header(2, "Anchors (blocks/s)").only(Target.SPEED);
        num(2, "Crouch", "Speed shown at the crouch mark (vanilla 1.30)", 10, 1500, 10, "", i -> i.speedCrouch,
            (i, v) -> { i.speedCrouch = v; i.sanitize(); }).dec(2).only(Target.SPEED);
        num(2, "Walk", "Speed shown at the walk mark (vanilla 4.32)", 20, 3000, 10, "", i -> i.speedWalk,
            (i, v) -> { i.speedWalk = v; i.sanitize(); }).dec(2).only(Target.SPEED);
        num(2, "Sprint", "Speed that fills the bar completely (vanilla 5.61)", 30, 4000, 10, "", i -> i.speedSprint,
            (i, v) -> { i.speedSprint = v; i.sanitize(); }).dec(2).only(Target.SPEED);
        num(2, "Max", "Speed that fills the overspeed layer completely (vanilla 9.60)", 40, 9000, 10, "", i -> i.speedMax,
            (i, v) -> { i.speedMax = v; i.sanitize(); }).dec(2).only(Target.SPEED);
        header(2, "Display").only(Target.SPEED);
        row(2, "Show speed", "Show the speed in blocks/s next to the bar, colored by how fast you are", i -> i.speedShowText ? "ON" : "OFF",
            (i, d) -> i.speedShowText = !i.speedShowText).only(Target.SPEED);
        row(2, "Show accel", "Also show acceleration (change of speed, blocks/s per second)", i -> i.speedShowAccel ? "ON" : "OFF",
            (i, d) -> i.speedShowAccel = !i.speedShowAccel).only(Target.SPEED);
        row(2, "Tick marks", "Small marks on the bar at the crouch and walk speeds", i -> i.speedMarks ? "ON" : "OFF",
            (i, d) -> i.speedMarks = !i.speedMarks).only(Target.SPEED);
        color(2, "Forward color", Edit.DEALT, "Bar color while moving forward", i -> i.dealtColor & 0xFFFFFF,
            (i, d) -> i.dealtColor = 0xFF000000 | nextFrom(PALETTE, i.dealtColor & 0xFFFFFF, d)).only(Target.SPEED);
        color(2, "Backward color", Edit.TAKEN, "Bar color while moving backward", i -> i.takenColor & 0xFFFFFF,
            (i, d) -> i.takenColor = 0xFF000000 | nextFrom(PALETTE, i.takenColor & 0xFFFFFF, d)).only(Target.SPEED);
        color(2, "Overspeed color", Edit.CRIT, "Color of the extra layer when you go faster than sprinting", i -> i.critColor & 0xFFFFFF,
            (i, d) -> i.critColor = 0xFF000000 | nextFrom(PALETTE, i.critColor & 0xFFFFFF, d)).only(Target.SPEED);

        // ================= Global =================
        header(3, "HUD");
        row(3, "HUD enabled", "Master switch for everything (hit tracking keeps running)",
            i -> cfg().hudEnabled ? "ON" : "OFF", (i, d) -> cfg().hudEnabled = !cfg().hudEnabled);
        row(3, "Snap guides", "Snap to screen edges, center and other items while dragging (hold Ctrl to bypass)",
            i -> cfg().snap ? "ON" : "OFF", (i, d) -> cfg().snap = !cfg().snap);
        header(3, "Detection");
        num(3, "Reg timeout", "Max ticks to wait for the server to confirm a swing. Raise it on high ping",
            2, 40, 1, "t", i -> cfg().confirmTimeoutTicks, (i, v) -> cfg().confirmTimeoutTicks = v);
        header(3, "Reset");
        props.add(new Prop(3, "Reset all", "Restore the default lanes and settings (Ctrl+Z can undo)", Kind.ACTION, Edit.NONE,
            i -> confirmReset ? "Click again!" : "Reset", null, null));
    }

    // ------------------------------------------------------------- Prop 생성 보조
    private Prop header(int pg, String n) {
        Prop p = new Prop(pg, n, null, Kind.HEADER, Edit.NONE, null, null, null);
        props.add(p);
        return p;
    }

    private Prop row(int pg, String n, String tip, Function<Indicator, String> g, BiConsumer<Indicator, Integer> a) {
        Prop p = new Prop(pg, n, tip, Kind.NORMAL, Edit.NONE, g, a, null);
        props.add(p);
        return p;
    }

    /**
     * 숫자 행. 양 끝 절반 클릭 = 한 단계 증감(Shift = x10), 숫자 글자를 클릭하면 값을 직접 입력(Enter 적용, ESC 취소).
     * 범위를 벗어난 값은 min/max 로 보정된다.
     */
    private Prop num(int pg, String n, String tip, final int min, final int max, final int step, String unit,
                     final ToIntFunction<Indicator> g, final BiConsumer<Indicator, Integer> s) {
        final Prop[] ref = new Prop[1];
        Prop p = new Prop(pg, n, tip, Kind.NUMBER, Edit.NUMBER,
            i -> edit == Edit.NUMBER && numProp == ref[0] ? buf + "_" : fmtNum(ref[0], g.applyAsInt(i)),
            (i, d) -> s.accept(i, clamp(g.applyAsInt(i) + d * step, min, max)), null);
        ref[0] = p;
        p.min = min; p.max = max; p.step = step; p.unit = unit; p.getI = g; p.setI = s;
        props.add(p);
        return p;
    }

    private static String rawNum(Prop p, int v) {
        return p.decimals > 0 ? String.format(java.util.Locale.ROOT, "%." + p.decimals + "f", v / Math.pow(10, p.decimals)) : String.valueOf(v);
    }

    private static String fmtNum(Prop p, int v) {
        return v == 0 && p.zeroText != null ? p.zeroText : rawNum(p, v) + p.unit;
    }

    private Prop text(int pg, String n, final Edit target, String tip, final Function<Indicator, String> g) {
        Prop p = new Prop(pg, n, tip, Kind.TEXT, target, i -> edit == target ? buf + "_" : g.apply(i), null, null);
        props.add(p);
        return p;
    }

    private Prop color(int pg, String n, final Edit target, String tip, final ToIntFunction<Indicator> c,
                       BiConsumer<Indicator, Integer> a) {
        Prop p = new Prop(pg, n, tip, Kind.COLOR, target,
            i -> edit == target ? "#" + buf + "_" : hex(c.applyAsInt(i)), a, c);
        props.add(p);
        return p;
    }

    private static K27Config cfg() { return K27Mod.config; }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }
    private static boolean ctrl() { return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL); }
    private static boolean shift() { return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT); }

    private static <E extends Enum<E>> E cycle(E e, int dir) {
        E[] v = e.getDeclaringClass().getEnumConstants();
        return v[(e.ordinal() + (dir < 0 ? -1 : 1) + v.length) % v.length];
    }

    private static int nextFrom(int[] palette, int cur, int dir) {
        int idx = 0;
        for (int k = 0; k < palette.length; k++) if (palette[k] == cur) idx = k;
        return palette[(idx + (dir < 0 ? -1 : 1) + palette.length) % palette.length];
    }

    private static String fit(String s, int maxW) {
        if (Gfx.textWidth(s) <= maxW) return s;
        while (s.length() > 1 && Gfx.textWidth(s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private static boolean in(int mx, int my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** 앵커를 바꿀 때 레인이 화면에서 움직이지 않도록 오프셋을 환산 */
    private void changeAnchor(Indicator i, int d) {
        i.layout(width, height);
        float ax = i.rx, ay = i.ry;
        i.anchor = cycle(i.anchor, d);
        i.setAbs(ax, ay, width, height);
    }

    private String tabName(int t) {
        if (t == 2 && selected != null) {
            if (selected.kind == Indicator.Kind.TRADE) return "Trade";
            if (selected.kind == Indicator.Kind.SPEED) return "Speed";
            if (selected.kind == Indicator.Kind.ADVISOR) return "Advisor";
        }
        return TABS[t];
    }

    private int px() { return width - PANEL_W - 4; }
    // 윗줄 4개(+Lane +Gauge +Speed +Adv), 아랫줄 3개(Rotate Dup Del)
    private static int btnW(int k) { return k < 4 ? BTN_W4 : BTN_W; }
    private static int btnX(int px, int k) { return px + 4 + (k < 4 ? k * (BTN_W4 + 3) : (k - 4) * (BTN_W + 3)); }
    private static int btnY(int k) { return k < 4 ? 22 : 38; }
    private int rowsBottom() { return height - 24; }
    private int visRows() { return Math.max(1, (rowsBottom() - ROWS_TOP) / ROW_H); }

    private List<Prop> items() {
        List<Prop> l = new ArrayList<Prop>();
        Target want = selected == null ? Target.LANE
            : (selected.kind == Indicator.Kind.TRADE ? Target.TRADE : (selected.kind == Indicator.Kind.SPEED ? Target.SPEED
                : (selected.kind == Indicator.Kind.ADVISOR ? Target.ADVISOR : Target.LANE)));
        for (Prop p : props) {
            if (p.page == page && (p.tgt == Target.BOTH || p.tgt == want)) l.add(p);
        }
        return l;
    }

    private void layoutAll() {
        for (Indicator i : cfg().indicators) i.layout(width, height);
    }

    // ---------------------------------------------------------------- undo / redo
    private void pushUndo() {
        undo.push(cfg().toJson());
        while (undo.size() > 60) undo.removeLast();
        redo.clear();
    }

    private void restore(String json) {
        int idx = selected == null ? -1 : cfg().indicators.indexOf(selected);
        K27Config c = K27Config.fromJson(json);
        if (c == null) return;
        K27Mod.config = c;
        selected = idx >= 0 && idx < c.indicators.size() ? c.indicators.get(idx) : null;
        c.save();
    }

    private void doUndo() {
        if (undo.isEmpty()) return;
        redo.push(cfg().toJson());
        restore(undo.pop());
    }

    private void doRedo() {
        if (redo.isEmpty()) return;
        undo.push(cfg().toJson());
        restore(redo.pop());
    }

    // ---------------------------------------------------------------- 레인 조작
    private void addLane() {
        if (cfg().indicators.size() >= K27Config.MAX_LANES) return;
        pushUndo();
        Indicator n = new Indicator();
        n.name = "Lane " + (cfg().indicators.size() + 1);
        n.x = 20; n.y = 60 + 28 * cfg().indicators.size();
        cfg().indicators.add(n);
        selected = n;
        cfg().save();
    }

    private boolean hasKind(Indicator.Kind k) {
        for (Indicator i : cfg().indicators) if (i.kind == k) return true;
        return false;
    }

    private void addAdvisor() {
        if (cfg().indicators.size() >= K27Config.MAX_LANES || hasKind(Indicator.Kind.ADVISOR)) return;
        pushUndo();
        Indicator ad = K27Config.newAdvisor();
        cfg().indicators.add(ad);
        selected = ad;
        propScroll = 0;
        cfg().save();
    }

    private void addSpeed() {
        if (cfg().indicators.size() >= K27Config.MAX_LANES || hasKind(Indicator.Kind.SPEED)) return;
        pushUndo();
        Indicator sm = K27Config.newSpeedMeter();
        cfg().indicators.add(sm);
        selected = sm;
        propScroll = 0;
        cfg().save();
    }

    /** 항목을 90도 회전. 화면에서 차지하는 영역의 중심은 그대로 둔다 (undo/저장은 호출하는 쪽에서) */
    private void rotateItem(Indicator i, boolean clockwise) {
        i.layout(width, height);
        float cx = i.rx + i.sw() / 2f, cy = i.ry + i.sh() / 2f;
        if (clockwise) i.rotateCw(); else i.rotateCcw();
        i.setAbs(cx - i.sw() / 2f, cy - i.sh() / 2f, width, height);
    }

    /** 선택한 항목을 90도 시계 방향으로 회전 (버튼 / R 키) */
    private void rotateSelected() {
        if (selected == null) return;
        pushUndo();
        rotateItem(selected, true);
        cfg().save();
    }

    private void addGauge() {
        if (cfg().indicators.size() >= K27Config.MAX_LANES || hasKind(Indicator.Kind.TRADE)) return;
        pushUndo();
        Indicator g = K27Config.newGauge();
        g.y = 60 + 28 * cfg().indicators.size();
        cfg().indicators.add(g);
        selected = g;
        propScroll = 0;
        cfg().save();
    }

    private void duplicateSelected() {
        if (selected == null || selected.kind != Indicator.Kind.LANE || cfg().indicators.size() >= K27Config.MAX_LANES) return;
        pushUndo();
        Indicator c = K27Config.copyOf(selected);
        String nm = selected.name + " 2";
        c.name = nm.length() > 16 ? nm.substring(0, 16) : nm;
        c.y += 16;
        cfg().indicators.add(cfg().indicators.indexOf(selected) + 1, c);
        selected = c;
        cfg().save();
    }

    private void deleteSelected() {
        if (selected == null) return;
        pushUndo();
        int idx = cfg().indicators.indexOf(selected);
        cfg().indicators.remove(selected);
        selected = cfg().indicators.isEmpty() ? null : cfg().indicators.get(Math.min(idx, cfg().indicators.size() - 1));
        cfg().save();
    }

    private void closeEditor() {
        stopEdit();
        cfg().save();
        Mc.open(null);
    }

    // ---------------------------------------------------------------- render
    @Override
    public void render(int mx, int my, float partial) {
        layoutAll();
        handleWheel(mx, my);
        if (demo) spawnDemo();
        hoverTip = null;

        Gfx.rect(0, 0, width, height, 0x55000000);

        // 월드 위: 레인 윤곽 + 이름 + 스냅 가이드
        for (Indicator i : cfg().indicators) {
            boolean sel = i == selected;
            boolean hov = !dragging && mx < px() && in(mx, my, i.rx - 3, i.ry - 3, i.sw() + 6, i.sh() + 6);
            int oc = sel ? C_ACCENT : (hov ? 0xCCFFFFFF : 0x55FFFFFF);
            Gfx.outline(i.rx - 3, i.ry - 3, i.sw() + 6, i.sh() + 6, oc);
            float ty = i.ry - (i.labelMode != Indicator.LabelMode.NONE && i.horizontal() ? 24 : 14);
            Gfx.text(i.name + (i.enabled ? "" : " (off)"), i.rx, ty, sel ? C_ACCENT : 0x99FFFFFF);
        }
        if (!Float.isNaN(guideX)) Gfx.rect(guideX, 0, guideX + 1, height, 0xAAFF55FF);
        if (!Float.isNaN(guideY)) Gfx.rect(0, guideY, width, guideY + 1, 0xAAFF55FF);

        drawPanel(mx, my);
        drawStatus();
    }

    private void drawPanel(int mx, int my) {
        int px = px();
        Gfx.roundRect(px, 4, PANEL_W, height - 22, 4, C_PANEL);
        Gfx.outline(px, 4, PANEL_W, height - 22, C_BORDER);

        // 헤더
        Gfx.text("k27", px + 8, 8, C_ACCENT);
        Gfx.text("editor", px + 8 + Gfx.textWidth("k27 "), 8, C_DIM);
        button(px + PANEL_W - 62, 6, 36, 12, "Demo", demo, mx, my, demo ? 0xFF2D5A3A : C_BTN);
        button(px + PANEL_W - 22, 6, 16, 12, "x", true, mx, my, 0xFF5A2D2D);

        // 버튼 2줄: [+Lane][+Gauge][+Speed] / [Rotate][Dup][Del]
        boolean canAdd = cfg().indicators.size() < K27Config.MAX_LANES;
        boolean canDup = canAdd && selected != null && selected.kind == Indicator.Kind.LANE;
        String[] bl = { "+Lane", "+Gauge", "+Speed", "+Adv", "Rotate", "Dup", "Del" };
        boolean[] be = { canAdd, canAdd && !hasKind(Indicator.Kind.TRADE), canAdd && !hasKind(Indicator.Kind.SPEED),
                         canAdd && !hasKind(Indicator.Kind.ADVISOR), selected != null, canDup, selected != null };
        String[] bt = { "Add a new lane (max " + K27Config.MAX_LANES + " items)", "Add the trade advantage gauge (only one)",
                        "Add the XP-bar style speedometer (only one)", "Add the trade / hit timing advisor (only one)",
                        "Rotate the selected item 90 degrees clockwise (R)",
                        "Duplicate the selected lane (Ctrl+D)", "Delete the selected item (Delete)" };
        for (int k = 0; k < 7; k++) {
            button(btnX(px, k), btnY(k), btnW(k), 14, bl[k], be[k], mx, my, C_BTN);
            if (in(mx, my, btnX(px, k), btnY(k), btnW(k), 14)) hoverTip = bt[k];
        }

        drawLaneList(px, mx, my);

        // 탭
        int tw = (PANEL_W - 8) / TABS.length;
        for (int t = 0; t < TABS.length; t++) {
            int tx = px + 4 + t * tw;
            boolean on = t == page, hov = in(mx, my, tx, TABS_Y, tw, 14);
            Gfx.roundRect(tx + 1, TABS_Y, tw - 2, 14, 3, on ? 0xFF24243C : (hov ? C_BTN_HOVER : C_BTN));
            if (on) Gfx.rect(tx + 3, TABS_Y + 13, tx + tw - 3, TABS_Y + 14, C_ACCENT);
            String tn = tabName(t);
            Gfx.text(tn, tx + tw / 2f - Gfx.textWidth(tn) / 2f, TABS_Y + 3, on ? C_TEXT : C_DIM);
        }

        // 속성 행
        boolean needLane = page < 3 && selected == null;
        if (needLane) {
            Gfx.text("Select a lane (list or click its bar)", px + 8, ROWS_TOP + 4, C_DIM);
            return;
        }
        List<Prop> items = items();
        int vis = visRows();
        propScroll = clamp(propScroll, 0, Math.max(0, items.size() - vis));
        for (int k = 0; k < vis && propScroll + k < items.size(); k++) {
            drawItem(px, ROWS_TOP + k * ROW_H, items.get(propScroll + k), mx, my);
        }
        if (items.size() > vis) { // 스크롤바
            float trackH = vis * ROW_H, th = Math.max(10f, trackH * vis / items.size());
            float ty = ROWS_TOP + (trackH - th) * propScroll / (float) (items.size() - vis);
            Gfx.rect(px + PANEL_W - 5, ROWS_TOP, px + PANEL_W - 3, ROWS_TOP + trackH, 0x33FFFFFF);
            Gfx.rect(px + PANEL_W - 5, ty, px + PANEL_W - 3, ty + th, 0xAAFFFFFF);
        }
    }

    private void drawLaneList(int px, int mx, int my) {
        int lx = px + 4, lw = PANEL_W - 8, listH = LANE_ROWS * ROW_H;
        Gfx.roundRect(lx, LIST_Y, lw, listH, 3, C_FIELD);
        List<Indicator> l = cfg().indicators;
        if (l.isEmpty()) { Gfx.text("No lanes - click + Add", lx + 6, LIST_Y + 18, C_DIM); return; }
        laneScroll = clamp(laneScroll, 0, Math.max(0, l.size() - LANE_ROWS));
        for (int r = 0; r < LANE_ROWS && laneScroll + r < l.size(); r++) {
            Indicator i = l.get(laneScroll + r);
            int y = LIST_Y + r * ROW_H;
            boolean sel = i == selected, hov = in(mx, my, lx, y, lw - 6, ROW_H);
            if (sel) Gfx.rect(lx + 1, y, lx + lw - 1, y + ROW_H, 0x405AA9FF);
            else if (hov) Gfx.rect(lx + 1, y, lx + lw - 1, y + ROW_H, 0x18FFFFFF);
            // 체크박스
            Gfx.outline(lx + 4, y + 2, 9, 9, C_DIM);
            if (i.enabled) Gfx.rect(lx + 6, y + 4, lx + 11, y + 9, C_ON);
            Gfx.text(fit(i.name, lw - 60), lx + 18, y + 3, sel ? C_TEXT : C_DIM);
            String tag = i.kind == Indicator.Kind.TRADE ? "TR" : i.kind == Indicator.Kind.SPEED ? "SP" : i.kind == Indicator.Kind.ADVISOR ? "AD"
                : (i.style == Indicator.Style.XP_BAR ? "XP" : (i.style == Indicator.Style.CLASSIC ? "CLS" : "OC"));
            Gfx.text(tag, lx + lw - 10 - Gfx.textWidth(tag), y + 3, 0x66FFFFFF);
            if (hov) hoverTip = "Click to select | checkbox toggles visibility";
        }
        if (l.size() > LANE_ROWS) {
            float th = Math.max(8f, listH * LANE_ROWS / (float) l.size());
            float ty = LIST_Y + (listH - th) * laneScroll / (float) (l.size() - LANE_ROWS);
            Gfx.rect(lx + lw - 4, LIST_Y, lx + lw - 2, LIST_Y + listH, 0x33FFFFFF);
            Gfx.rect(lx + lw - 4, ty, lx + lw - 2, ty + th, 0xAAFFFFFF);
        }
    }

    private void button(int x, int y, int w, int h, String label, boolean enabled, int mx, int my, int base) {
        boolean hov = enabled && in(mx, my, x, y, w, h);
        Gfx.roundRect(x, y, w, h, 3, hov ? C_BTN_HOVER : base);
        Gfx.text(label, x + w / 2f - Gfx.textWidth(label) / 2f, y + (h - 8) / 2f, enabled ? C_TEXT : 0x55FFFFFF);
    }

    private void drawItem(int px, int y, Prop p, int mx, int my) {
        if (p.kind == Kind.HEADER) {
            Gfx.text(p.name, px + 8, y + 3, C_ACCENT);
            Gfx.rect(px + 12 + Gfx.textWidth(p.name), y + 7, px + PANEL_W - 8, y + 8, C_BORDER);
            return;
        }
        boolean hov = in(mx, my, px + 4, y, PANEL_W - 12, ROW_H);
        boolean editing = edit != Edit.NONE && edit == p.edit && (p.kind != Kind.NUMBER || p == numProp);
        if (hov) { Gfx.roundRect(px + 4, y, PANEL_W - 12, ROW_H - 1, 3, 0x22FFFFFF); hoverTip = p.tip; }
        Gfx.text(p.name, px + 12, y + 3, C_DIM);

        String v = p.get.apply(selected);
        int vc = "ON".equals(v) ? C_ON : ("OFF".equals(v) ? C_OFF : C_TEXT);
        if (p.kind == Kind.ACTION) vc = confirmReset ? 0xFFFFAA00 : C_OFF;
        int vw = Gfx.textWidth(v), vx = px + PANEL_W - 14 - vw;
        if (editing) {
            Gfx.roundRect(vx - 4, y, vw + 8, ROW_H - 1, 3, C_FIELD);
            Gfx.outline(vx - 4, y, vw + 8, ROW_H - 1, C_ACCENT);
        } else if (hov && p.kind != Kind.ACTION && p.kind != Kind.TEXT) {
            Gfx.text("<", px + 5, y + 3, 0xAAFFFFFF);
            Gfx.text(">", px + PANEL_W - 12, y + 3, 0xAAFFFFFF);
        }
        Gfx.text(v, vx, y + 3, vc);
        if (p.kind == Kind.NUMBER && !editing && hov && in(mx, my, vx - 4, y, vw + 8, ROW_H)) {
            Gfx.rect(vx, y + ROW_H - 2, vx + vw, y + ROW_H - 1, 0xAAFFFFFF); // 입력 가능 표시
        }
        if (p.kind == Kind.NUMBER && hov) {
            hoverTip = "[" + rawNum(p, p.min) + " ~ " + rawNum(p, p.max) + "] Click the number to type a value, or the sides to step. " + p.tip;
        }
        if (p.kind == Kind.COLOR && selected != null) {
            int sx = vx - 14;
            Gfx.rect(sx - 1, y + 1, sx + 9, y + 11, 0xFF000000);
            Gfx.rect(sx, y + 2, sx + 8, y + 10, 0xFF000000 | p.color.applyAsInt(selected));
        }
    }

    private void drawStatus() {
        String t = hoverTip != null ? hoverTip
            : "Drag: move | Arrows: nudge (Shift x10) | Tab: next | Ctrl+Z/Y: undo/redo | Wheel: scroll | "
              + (cfg().requireShift ? "Shift+" : "") + Keyboard.getKeyName(cfg().openKey) + " / ESC: close";
        int maxW = px() - 14, col = hoverTip != null ? C_TEXT : 0x99FFFFFF;
        if (Gfx.textWidth(t) <= maxW) { Gfx.text(t, 6, height - 12, col); return; }
        // 긴 설명은 공백 기준으로 두 줄에 나눠 그린다 (둘째 줄이 넘치면 ..)
        int cut = t.length();
        while (cut > 1 && Gfx.textWidth(t.substring(0, cut)) > maxW) cut--;
        int sp = t.lastIndexOf(' ', cut);
        if (sp > 0) cut = sp;
        Gfx.text(t.substring(0, cut).trim(), 6, height - 22, col);
        Gfx.text(fit(t.substring(cut).trim(), maxW), 6, height - 12, col);
    }

    private void spawnDemo() {
        long now = System.nanoTime();
        if (now - lastDemo < 450_000_000L) return;
        lastDemo = now;
        boolean dealt = rnd.nextBoolean();
        Note n = new Note(dealt ? Note.Type.DEALT : Note.Type.TAKEN, dealt && rnd.nextInt(4) == 0, dealt && rnd.nextBoolean());
        if (dealt) n.latencyTicks = 1 + rnd.nextInt(3);
        HitTracker.dispatchVisual(n);
    }

    private void handleWheel(int mx, int my) {
        int dw = Mouse.getDWheel();
        if (dw == 0 || mx < px()) return;
        int step = dw > 0 ? -1 : 1;
        if (in(mx, my, px() + 4, LIST_Y, PANEL_W - 8, LANE_ROWS * ROW_H)) {
            laneScroll = clamp(laneScroll + step, 0, Math.max(0, cfg().indicators.size() - LANE_ROWS));
        } else if (my >= ROWS_TOP) {
            propScroll = clamp(propScroll + step, 0, Math.max(0, items().size() - visRows()));
        }
    }

    // ----------------------------------------------------------------- 텍스트/HEX 입력
    private void startEdit(Edit e) {
        if (selected == null) return;
        pushUndo();
        edit = e;
        switch (e) {
            case NAME:  buf = selected.name; break;
            case LABEL: buf = selected.customLabel; break;
            case DEALT: buf = hex(selected.dealtColor).substring(1); break;
            case TAKEN: buf = hex(selected.takenColor).substring(1); break;
            case CRIT:  buf = hex(selected.critColor).substring(1); break;
            case SPRINT: buf = hex(selected.sprintColor).substring(1); break;
            default:    buf = hex(selected.barColor).substring(1); break;
        }
    }

    private void applyBuf() {
        if (selected == null) return;
        if (edit == Edit.NAME) { if (!buf.isEmpty()) selected.name = buf; return; }
        if (edit == Edit.LABEL) { selected.customLabel = buf; return; }
        if (buf.length() != 6) return;
        int rgb = Integer.parseInt(buf, 16);
        if (edit == Edit.DEALT) selected.dealtColor = 0xFF000000 | rgb;
        else if (edit == Edit.TAKEN) selected.takenColor = 0xFF000000 | rgb;
        else if (edit == Edit.CRIT) selected.critColor = 0xFF000000 | rgb;
        else if (edit == Edit.SPRINT) selected.sprintColor = 0xFF000000 | rgb;
        else if (edit == Edit.BAR) selected.barColor = (selected.barColor & 0xFF000000) | rgb;
    }

    private void startNumEdit(Prop p) {
        if (p.getI == null || (page < 3 && selected == null)) return;
        pushUndo();
        edit = Edit.NUMBER;
        numProp = p;
        numFresh = true;
        buf = rawNum(p, p.getI.applyAsInt(selected));
    }

    /** 입력한 숫자를 범위로 보정해서 적용 (비었거나 '-' 뿐이면 변경 없음) */
    private void commitNum() {
        if (numProp == null || buf.isEmpty() || "-".equals(buf) || ".".equals(buf)) return;
        try {
            long v = Math.round(Double.parseDouble(buf) * Math.pow(10, numProp.decimals));
            numProp.setI.accept(selected, (int) Math.max(numProp.min, Math.min(numProp.max, v)));
        } catch (NumberFormatException ignored) {
            // 6자리 제한이라 사실상 도달하지 않음
        }
    }

    private void stopEdit() {
        if (edit == Edit.NUMBER) commitNum();
        if (edit != Edit.NONE) { edit = Edit.NONE; numProp = null; cfg().save(); }
    }

    // ----------------------------------------------------------------- 마우스
    @Override
    public void mouseClicked(int mx, int my, int button) {
        stopEdit();
        layoutAll();
        int px = px();
        if (mx >= px) { clickPanel(mx, my, px); return; }
        confirmReset = false;

        Indicator hit = null;
        List<Indicator> l = cfg().indicators;
        for (int k = l.size() - 1; k >= 0; k--) {
            Indicator i = l.get(k);
            if (in(mx, my, i.rx - 3, i.ry - 3, i.sw() + 6, i.sh() + 6)) { hit = i; break; }
        }
        selected = hit;
        if (hit != null) {
            dragging = true; dragPushed = false;
            dragDX = mx - hit.rx; dragDY = my - hit.ry;
        }
    }

    private void clickPanel(int mx, int my, int px) {
        // 헤더
        if (in(mx, my, px + PANEL_W - 62, 6, 36, 12)) { demo = !demo; return; }
        if (in(mx, my, px + PANEL_W - 22, 6, 16, 12)) { closeEditor(); return; }

        for (int k = 0; k < 7; k++) {
            if (!in(mx, my, btnX(px, k), btnY(k), btnW(k), 14)) continue;
            switch (k) {
                case 0: addLane(); break;
                case 1: addGauge(); break;
                case 2: addSpeed(); break;
                case 3: addAdvisor(); break;
                case 4: rotateSelected(); break;
                case 5: duplicateSelected(); break;
                default: deleteSelected(); break;
            }
            return;
        }

        // 레인 목록
        if (in(mx, my, px + 4, LIST_Y, PANEL_W - 8, LANE_ROWS * ROW_H)) {
            int idx = laneScroll + (my - LIST_Y) / ROW_H;
            if (idx >= 0 && idx < cfg().indicators.size()) {
                Indicator i = cfg().indicators.get(idx);
                if (mx < px + 4 + 15) { pushUndo(); i.enabled = !i.enabled; cfg().save(); }
                selected = i;
                propScroll = 0;
            }
            return;
        }

        // 탭
        if (my >= TABS_Y && my < TABS_Y + 14) {
            int tw = (PANEL_W - 8) / TABS.length;
            int t = clamp((mx - px - 4) / tw, 0, TABS.length - 1);
            if (t != page) { page = t; propScroll = 0; confirmReset = false; }
            return;
        }

        // 속성 행
        if (my < ROWS_TOP || my >= rowsBottom()) return;
        if (page < 3 && selected == null) return;
        List<Prop> items = items();
        int idx = propScroll + (my - ROWS_TOP) / ROW_H;
        if (idx < 0 || idx >= items.size()) return;
        Prop p = items.get(idx);
        if (p.kind == Kind.HEADER) return;
        if (p.kind != Kind.ACTION) confirmReset = false;
        activate(p, mx, px);
    }

    private void activate(Prop p, int mx, int px) {
        int mult = shift() ? 10 : 1;
        int dir = mx < px + PANEL_W / 2 ? -1 : 1;
        switch (p.kind) {
            case NUMBER: {
                String v = p.get.apply(selected);
                int vw = Gfx.textWidth(v), vx = px + PANEL_W - 14 - vw;
                if (mx >= vx - 4 && mx < vx + vw + 4) {
                    startNumEdit(p);          // 숫자 글자 클릭 = 직접 입력
                } else {
                    pushUndo();
                    p.adj.accept(selected, dir * mult);
                    cfg().save();
                }
                break;
            }
            case TEXT:
                startEdit(p.edit);
                break;
            case COLOR:
                if (mx < px + 16 || mx >= px + PANEL_W - 16) {
                    pushUndo();
                    p.adj.accept(selected, mx < px + 16 ? -1 : 1);
                    cfg().save();
                } else {
                    startEdit(p.edit);
                }
                break;
            case ACTION:
                if (!confirmReset) { confirmReset = true; break; }
                confirmReset = false;
                pushUndo();
                K27Mod.config = K27Config.defaults();
                selected = null;
                cfg().save();
                break;
            default:
                pushUndo();
                p.adj.accept(selected, dir * mult);
                cfg().save();
        }
    }

    // ---- 드래그 + 스냅
    @Override
    public void mouseDragged(int mx, int my, int button, long time) {
        if (!dragging || selected == null) return;
        if (!dragPushed) { pushUndo(); dragPushed = true; }
        float ax = mx - dragDX, ay = my - dragDY;
        guideX = Float.NaN; guideY = Float.NaN;
        if (cfg().snap && !ctrl()) {
            float[] r = snap(selected, ax, ay);
            ax = r[0]; ay = r[1];
        }
        // 레인이 화면 밖으로 완전히 사라지지 않게
        ax = Math.max(-selected.sw() + 10, Math.min(width - 10, ax));
        ay = Math.max(-selected.sh() + 10, Math.min(height - 10, ay));
        selected.setAbs(ax, ay, width, height);
    }

    private float[] snap(Indicator d, float ax, float ay) {
        float lw = d.sw(), lh = d.sh();
        List<float[]> cx = new ArrayList<float[]>(), cy = new ArrayList<float[]>();
        cx.add(new float[] { 0, 0 });
        cx.add(new float[] { (width - lw) / 2f, width / 2f });
        cx.add(new float[] { width - lw, width });
        cy.add(new float[] { 0, 0 });
        cy.add(new float[] { (height - lh) / 2f, height / 2f });
        cy.add(new float[] { height - lh, height });
        for (Indicator o : cfg().indicators) {
            if (o == d || !o.enabled) continue;
            cx.add(new float[] { o.rx, o.rx });
            cx.add(new float[] { o.rx + o.sw() - lw, o.rx + o.sw() });
            cx.add(new float[] { o.rx + (o.sw() - lw) / 2f, o.rx + o.sw() / 2f });
            cy.add(new float[] { o.ry, o.ry });
            cy.add(new float[] { o.ry + o.sh() - lh, o.ry + o.sh() });
            cy.add(new float[] { o.ry + (o.sh() - lh) / 2f, o.ry + o.sh() / 2f });
        }
        float[] bx = best(ax, cx), by = best(ay, cy);
        if (bx != null) { ax = bx[0]; guideX = bx[1]; }
        if (by != null) { ay = by[0]; guideY = by[1]; }
        return new float[] { ax, ay };
    }

    private static float[] best(float v, List<float[]> cands) {
        float[] pick = null;
        float bd = SNAP + 0.01f;
        for (float[] c : cands) {
            float dist = Math.abs(v - c[0]);
            if (dist < bd) { bd = dist; pick = c; }
        }
        return pick;
    }

    @Override
    public void mouseReleased(int mx, int my, int button) {
        if (dragging) { dragging = false; guideX = Float.NaN; guideY = Float.NaN; cfg().save(); }
    }

    // ----------------------------------------------------------------- 키보드
    @Override
    public void keyPressed(char c, int code) {
        if (edit == Edit.NUMBER) {
            if (code == Keyboard.KEY_RETURN) { stopEdit(); return; }
            if (code == Keyboard.KEY_ESCAPE) { edit = Edit.NONE; numProp = null; return; } // 취소
            if (code == Keyboard.KEY_BACK) {
                buf = numFresh || buf.isEmpty() ? "" : buf.substring(0, buf.length() - 1);
                numFresh = false;
            } else if (Character.isDigit(c) || (c == '-' && numProp != null && numProp.min < 0 && (numFresh || buf.isEmpty()))
                    || (c == '.' && numProp != null && numProp.decimals > 0 && (numFresh || !buf.contains(".")))) {
                if (numFresh) { buf = ""; numFresh = false; }
                if (buf.length() < 8) buf += c;
            }
            return;
        }
        if (edit != Edit.NONE && selected != null) {
            if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_ESCAPE) { stopEdit(); return; }
            if (code == Keyboard.KEY_BACK) {
                if (!buf.isEmpty()) buf = buf.substring(0, buf.length() - 1);
            } else if (edit == Edit.LABEL || edit == Edit.NAME) {
                if (c >= 32 && c != 127 && buf.length() < 16) buf += c;
            } else if (buf.length() < 6 && Character.digit(c, 16) >= 0) {
                buf += Character.toUpperCase(c);
            }
            applyBuf();
            return;
        }

        if (ctrl()) {
            if (code == Keyboard.KEY_Z) { if (shift()) doRedo(); else doUndo(); return; }
            if (code == Keyboard.KEY_Y) { doRedo(); return; }
            if (code == Keyboard.KEY_D) { duplicateSelected(); return; }
        }
        if (code == Keyboard.KEY_ESCAPE) { closeEditor(); return; }
        if (code == Keyboard.KEY_R && !ctrl()) { rotateSelected(); return; }
        if (code == Keyboard.KEY_DELETE) { deleteSelected(); return; }
        if (code == Keyboard.KEY_TAB) {
            List<Indicator> l = cfg().indicators;
            if (!l.isEmpty()) {
                int idx = selected == null ? -1 : l.indexOf(selected);
                selected = l.get((idx + (shift() ? l.size() - 1 : 1)) % l.size());
                propScroll = 0;
            }
            return;
        }
        if (selected == null) return;

        int step = shift() ? 10 : 1;
        int dx = 0, dy = 0;
        if (code == Keyboard.KEY_LEFT) dx = -step;
        else if (code == Keyboard.KEY_RIGHT) dx = step;
        else if (code == Keyboard.KEY_UP) dy = -step;
        else if (code == Keyboard.KEY_DOWN) dy = step;
        else return;
        long now = System.currentTimeMillis();
        if (now - lastNudge > 600) pushUndo(); // 연속 입력은 하나의 실행취소 단위로
        lastNudge = now;
        selected.x += dx;
        selected.y += dy;
        cfg().save();
    }
}
