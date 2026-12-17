package dev.k27.indicator;

import dev.k27.core.Note;

import java.util.ArrayList;
import java.util.List;

/** 인디케이터 바 1개 (osu!mania 의 레인 1개에 해당). 설정값 + 런타임 노트 목록. */
public class Indicator {
    /** LANE: 힛이 흐르는 레인 / TRADE: 트레이드 우세 게이지 (같은 편집/스타일 기능을 공유) */
    /** LANE: 힛 레인 / TRADE: 트레이드 우세 게이지 / SPEED: XP바 스타일 속도계. 모두 같은 편집/스타일/회전 기능을 공유 */
    public enum Kind { LANE, TRADE, SPEED, ADVISOR }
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
    // ---- SPEED 속도계 설정
    /** 시선 방향 기준 속도 (ON: 앞으로 가는 속도만 +, 옆/뒤는 낮거나 -). OFF: 방향과 상관없는 실제 속도 */
    public boolean speedRelative = true;
    /** 수직 이동까지 포함 (Relative 가 ON 이면 시선의 pitch 도 반영) */
    public boolean speedVertical = false;
    public boolean speedSmooth = true;
    /** 속도 효과(포션 등) 수동 보정 배율(%): 이만큼 빠른 속도를 기준 속도로 본다 */
    public int speedScalePct = 100;
    /** 기준 속도(1/100 블록/초): 웅크리기 / 걷기 / 달리기(막대 가득) / 최대(막대 + 초과 표시) */
    public int speedCrouch = 130, speedWalk = 432, speedSprint = 561, speedMax = 960;
    public boolean speedShowText = true, speedShowAccel = false, speedMarks = true;

    // ---- ADVISOR (트레이드/힛 타이밍 어드바이저) 설정
    /** 공격 사거리(1/100 블록, 중심 간 거리 기준). 바닐라 3.0 + 히트박스 여유 */
    public int advReach = 320;
    /** 상대가 나를 칠 수 있게 된 뒤 실제로 치기까지 걸리는 반응 시간(틱) */
    public int advOppDelay = 2;
    /** 스프린트 힛/해제 뒤 다시 달리기 시작하기까지 틱 (1 = 스프린트 키 고정, 3~4 = 더블탭 W) */
    public int advResprint = 1;
    /** 시뮬레이션이 내다보는 길이(틱) */
    public int advHorizon = 30;
    /** 막대가 보여주는 앞으로의 틱 수 */
    public int advSpan = 20;
    /** 핑의 절반만큼 클릭 시점을 앞당겨 표시 */
    public boolean advLatencyComp = true;
    public boolean advShowTag = true, advShowHint = true;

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
    public transient float shownOver;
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
        // 바닐라 GUI 의 정수 나눗셈처럼 내림 (예: 경험치바 x = (폭 - 182) / 2)
        rx = (float) Math.floor(fx() * (screenW - sw()) + x);
        ry = (float) Math.floor(fy() * (screenH - sh()) + y);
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
        advReach = clamp(advReach, 250, 400);
        advOppDelay = clamp(advOppDelay, 0, 6);
        advResprint = clamp(advResprint, 1, 8);
        advHorizon = clamp(advHorizon, 20, 50);
        advSpan = clamp(advSpan, 10, 30);
        speedScalePct = clamp(speedScalePct, 25, 400);
        speedCrouch = clamp(speedCrouch, 10, 1500);
        speedWalk = clamp(speedWalk, speedCrouch + 10, 3000);
        speedSprint = clamp(speedSprint, speedWalk + 10, 4000);
        speedMax = clamp(speedMax, speedSprint + 10, 9000);
        tradeSpacingPct = clamp(tradeSpacingPct, 0, 50);
    }

    /** 세로 배치일 때 글자 줄 높이 */
    public static final int TEXT_H = 12;

    public boolean horizontal() { return direction == Direction.RIGHT || direction == Direction.LEFT; }
    /** 글자가 붙는 모듈(게이지/속도계)인지 */
    public boolean isModule() { return kind != Kind.LANE; }

    /** 모듈의 글자 영역 길이: 가로 배치에서는 바 옆 영역의 너비, 세로 배치에서는 모듈 상자의 최소 너비 */
    public int textLen() {
        if (kind == Kind.TRADE) return tradeShowDist ? 96 : 64;
        if (kind == Kind.SPEED) return !(speedShowText || speedShowAccel) ? 0 : (speedShowAccel && speedShowText ? 96 : 64);
        if (kind == Kind.ADVISOR) return 64 + (advShowTag ? 40 : 0) + (advShowHint ? 56 : 0);
        return 0;
    }

    /** 바 자체의 크기 */
    public int barW() { return horizontal() ? length : thickness; }
    public int barH() { return horizontal() ? thickness : length; }

    /**
     * 편집/배치 기준 상자 크기. 모듈은 바의 "양의 쪽 끝"(채움이 커지는 방향) 쪽에 글자가 붙는다.
     *  RIGHT: 바 + 오른쪽 글자 / LEFT: 왼쪽 글자 + 바 / DOWN: 바 + 아래 글자 / UP: 위 글자 + 바
     */
    public int w() {
        if (!isModule()) return barW();
        return horizontal() ? barW() + textLen() : Math.max(barW(), textLen());
    }

    public int h() {
        if (!isModule()) return barH();
        return horizontal() ? barH() : barH() + (textLen() > 0 ? TEXT_H : 0);
    }

    /** 상자 안에서 바의 좌상단 위치 */
    public int barX() {
        if (!isModule()) return 0;
        return horizontal() ? (direction == Direction.LEFT ? textLen() : 0) : (w() - barW()) / 2;
    }

    public int barY() {
        if (!isModule() || horizontal()) return 0;
        return direction == Direction.UP && textLen() > 0 ? TEXT_H : 0;
    }

    /** 90도 반시계 방향 회전 (RIGHT → UP → LEFT → DOWN) */
    public void rotateCcw() {
        switch (direction) {
            case RIGHT: direction = Direction.UP; break;
            case UP:    direction = Direction.LEFT; break;
            case LEFT:  direction = Direction.DOWN; break;
            default:    direction = Direction.RIGHT; break;
        }
    }

    /** 90도 시계 방향 회전 (RIGHT → DOWN → LEFT → UP) */
    public void rotateCw() {
        switch (direction) {
            case RIGHT: direction = Direction.DOWN; break;
            case DOWN:  direction = Direction.LEFT; break;
            case LEFT:  direction = Direction.UP; break;
            default:    direction = Direction.RIGHT; break;
        }
    }

    public void accept(Note n) {
        if (kind != Kind.LANE) return;
        if (source == Source.DEALT && n.type != Note.Type.DEALT) return;
        if (source == Source.TAKEN && n.type != Note.Type.TAKEN) return;
        int delta = lastTick < 0 ? -1 : (int) (n.spawnTick - lastTick);
        lastTick = n.spawnTick;
        lastHitNanos = n.spawnNanos;
        entries.add(new Entry(n, delta));
        if (entries.size() > 64) entries.remove(0);
    }
}
