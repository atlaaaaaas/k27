package dev.k27.indicator;

import dev.k27.core.Note;

import java.util.ArrayList;
import java.util.List;

/** 인디케이터 바 1개 (osu!mania 의 레인 1개에 해당). 설정값 + 런타임 노트 목록. */
public class Indicator {
    /** LANE: 힛이 흐르는 레인 / TRADE: 트레이드 우세 게이지 (같은 편집/스타일 기능을 공유) */
    public enum Kind { LANE, TRADE }
    public enum Source { DEALT, TAKEN, BOTH }
    /** 노트가 바 시작점에서 출발해 이동하는 방향 */
    public enum Direction { RIGHT, LEFT, DOWN, UP }
    /** 노트 옆에 표시할 라벨. DELTA=직전 힛과의 틱 간격, LATENCY=스윙→서버 인정까지 틱 */
    /** XP_BAR: 마크 경험치바 스타일(기본) / CLASSIC: 기존 디자인 / ONECONFIG: 둥근 반투명 스타일 */
    public enum Style { XP_BAR, CLASSIC, ONECONFIG }
    /** 스프린트 힛 표시 방식. MARKER=바 아래에 작은 표식, COLOR=노트 색 변경(크리티컬이 우선) */
    public enum SprintMode { OFF, MARKER, COLOR }
    public enum LabelMode { NONE, DELTA, LATENCY, CUSTOM }
    /** 화면 어느 지점을 기준으로 x/y 오프셋을 적용할지 (해상도/GUI 스케일이 바뀌어도 위치 유지) */
    public enum Anchor { TOP_LEFT, TOP_CENTER, TOP_RIGHT, MIDDLE_LEFT, CENTER, MIDDLE_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }

    public String name = "Lane";
    public Kind kind = Kind.LANE;
    public boolean enabled = true;
    public Source source = Source.BOTH;
    public Direction direction = Direction.RIGHT;
    public Style style = Style.XP_BAR;

    public Anchor anchor = Anchor.TOP_LEFT;
    /** 앵커 기준 오프셋 */
    public int x = 20, y = 100;
    /** 레인 전체 크기 배율 (%) */
    public int scalePct = 100;
    public int length = 182, thickness = 5;
    public int noteSize = 2;
    public int scrollMs = 1000;
    public boolean fadeOut = false;
    /** 이 인디케이터 전체 불투명도 (%) */
    public int opacity = 100;
    /** ONECONFIG 스타일의 모서리 반지름 (GUI px) */
    public int cornerRadius = 3;
    /** 마지막 힛 이후 N초 지나면 바를 숨김 (0 = 항상 표시). 에디터에서는 항상 표시 */
    public int idleHideSec = 0;

    public int barColor = 0x66000000;
    public int dealtColor = 0xFF55FF55;
    public int takenColor = 0xFFFF5555;
    /** 크리티컬로 때린 힛 */
    public int critColor = 0xFFFFAA00;
    /** 스프린트로 때린 힛 */
    public int sprintColor = 0xFF55FFFF;
    public SprintMode sprintMode = SprintMode.MARKER;

    public LabelMode labelMode = LabelMode.NONE;
    public String customLabel = "";

    /** 바 위에 틱 눈금(0t, 5t, 10t ...) 표시 */
    public boolean ruler = false;
    /** 지난 힛 간격 통계로 "다음 힛이 들어올 구간"을 바 위에 음영으로 표시 (LANE) */
    public boolean predictBand = false;

    // ---- TRADE 게이지 설정
    /** 빠른/느린 힛율 평균 시간(ms) - 모멘텀 = 빠른 흐름 - 느린 흐름 */
    public int tradeFastMs = 1500, tradeSlowMs = 5000;
    /** 이 틱 동안 힛이 없으면 교전 종료로 보고 콤보 통계 초기화 */
    public int tradeResetTicks = 30;
    /** 콤보 지속 가능성을 계산하는 데 필요한 최소 힛 간격 표본 수 */
    public int tradeMinSamples = 3;
    /** 반응 속도(%): 높을수록 모멘텀(민감), 낮을수록 콤보 지속 가능성(안정) 비중 */
    public int tradeReactionPct = 50;
    /** 넉백 세기가 각 힛의 가중치에 미치는 정도(%), 0 = 무시 */
    public int tradeKbPct = 50;
    /** 인식 속도(%): 평균 창과 게이지 평활 시간을 이 비율만큼 빠르게 (100 = 기준, 클수록 민감) */
    public int tradeSpeedPct = 120;
    public boolean tradeShowProb = true, tradeShowArrow = true;
    /** 지연 보정: 내 콤보 리듬은 서버 확인 시각 대신 스윙 시각으로 재고, 예측 구간을 핑만큼 앞당겨 "클릭 타이밍"으로 표시 */
    public boolean tradeLatencyComp = true;
    /** 위치/거리 반영 비중(%): 누가 압박(전진/밀어냄)하는지 + 힛의 리치. 0 = 무시 */
    public int tradeSpacingPct = 25;
    /** 상대와의 거리를 게이지 옆에 표시 */
    public boolean tradeShowDist = false;
    public int rulerEveryTicks = 5;

    public transient List<Entry> entries = new ArrayList<Entry>();
    public transient long lastTick = -1;
    public transient long lastHitNanos = 0;
    /** TRADE 게이지의 화면 표시용 보간값 */
    public transient float shownGauge;
    public transient long shownNanos;
    /** layout() 이 계산한 화면상 좌상단 좌표 */
    public transient float rx, ry;

    public static class Entry {
        public final Note note;
        /** 이 인디케이터에서 직전 노트와의 틱 간격 (없으면 -1) */
        public final int delta;
        public Entry(Note note, int delta) { this.note = note; this.delta = delta; }
    }

    public float s() { return scalePct / 100f; }
    /** 배율 적용된 화면상 크기 */
    public float sw() { return w() * s(); }
    public float sh() { return h() * s(); }

    private float fx() {
        switch (anchor) {
            case TOP_CENTER: case CENTER: case BOTTOM_CENTER: return 0.5f;
            case TOP_RIGHT: case MIDDLE_RIGHT: case BOTTOM_RIGHT: return 1f;
            default: return 0f;
        }
    }

    private float fy() {
        switch (anchor) {
            case MIDDLE_LEFT: case CENTER: case MIDDLE_RIGHT: return 0.5f;
            case BOTTOM_LEFT: case BOTTOM_CENTER: case BOTTOM_RIGHT: return 1f;
            default: return 0f;
        }
    }

    /** 앵커 + 오프셋 → 화면 좌표 (정수 픽셀로 반올림) */
    public void layout(float screenW, float screenH) {
        rx = Math.round(fx() * (screenW - sw()) + x);
        ry = Math.round(fy() * (screenH - sh()) + y);
    }

    /** 화면 좌표(좌상단) → 오프셋 역변환 */
    public void setAbs(float ax, float ay, float screenW, float screenH) {
        x = Math.round(ax - fx() * (screenW - sw()));
        y = Math.round(ay - fy() * (screenH - sh()));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** 손상/구버전 설정 보정 (enum 이 null 이 되는 경우 등) */
    public void sanitize() {
        if (name == null) name = "Lane";
        if (kind == null) kind = Kind.LANE;
        if (kind == Kind.TRADE) direction = Direction.RIGHT;
        if (name.length() > 16) name = name.substring(0, 16);
        if (source == null) source = Source.BOTH;
        if (direction == null) direction = Direction.RIGHT;
        if (style == null) style = Style.XP_BAR;
        if (anchor == null) anchor = Anchor.TOP_LEFT;
        if (labelMode == null) labelMode = LabelMode.NONE;
        if (sprintMode == null) sprintMode = SprintMode.MARKER;
        if (customLabel == null) customLabel = "";
        if (entries == null) entries = new ArrayList<Entry>();
        length = clamp(length, 20, 600);
        thickness = clamp(thickness, 3, 80);
        noteSize = clamp(noteSize, 1, 40);
        scrollMs = clamp(scrollMs, 200, 5000);
        opacity = clamp(opacity, 10, 100);
        cornerRadius = clamp(cornerRadius, 0, 8);
        idleHideSec = clamp(idleHideSec, 0, 30);
        rulerEveryTicks = clamp(rulerEveryTicks, 1, 20);
        scalePct = clamp(scalePct, 50, 300);
        tradeFastMs = clamp(tradeFastMs, 500, 5000);
        tradeSlowMs = clamp(tradeSlowMs, 1000, 20000);
        if (tradeSlowMs <= tradeFastMs) tradeSlowMs = tradeFastMs * 2;
        tradeResetTicks = clamp(tradeResetTicks, 10, 100);
        tradeMinSamples = clamp(tradeMinSamples, 2, 5);
        tradeReactionPct = clamp(tradeReactionPct, 0, 100);
        tradeKbPct = clamp(tradeKbPct, 0, 100);
        tradeSpeedPct = clamp(tradeSpeedPct, 50, 300);
        tradeSpacingPct = clamp(tradeSpacingPct, 0, 50);
    }

    public static final int TRADE_TEXT_W = 64;

    public boolean horizontal() { return direction == Direction.RIGHT || direction == Direction.LEFT; }
    /** 바 자체의 가로 크기 */
    public int barW() { return horizontal() ? length : thickness; }
    /** 편집/배치 기준 가로 크기 (TRADE 는 오른쪽 글자 영역 포함) */
    public int w() { return kind == Kind.TRADE ? barW() + (tradeShowDist ? 96 : TRADE_TEXT_W) : barW(); }
    public int h() { return horizontal() ? thickness : length; }

    public void accept(Note n) {
        if (kind == Kind.TRADE) return;
        if (source == Source.DEALT && n.type != Note.Type.DEALT) return;
        if (source == Source.TAKEN && n.type != Note.Type.TAKEN) return;
        int delta = lastTick < 0 ? -1 : (int) (n.spawnTick - lastTick);
        lastTick = n.spawnTick;
        lastHitNanos = n.spawnNanos;
        entries.add(new Entry(n, delta));
        if (entries.size() > 64) entries.remove(0);
    }
}
