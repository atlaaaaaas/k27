package dev.k27.indicator;

import dev.k27.core.Note;

import java.util.ArrayList;
import java.util.List;

/** 인디케이터 바 1개 (osu!mania 의 레인 1개에 해당). 설정값 + 런타임 노트 목록. */
public class Indicator {
    public enum Source { DEALT, TAKEN, BOTH }
    /** 노트가 바 시작점에서 출발해 이동하는 방향 */
    public enum Direction { RIGHT, LEFT, DOWN, UP }
    /** 노트 옆에 표시할 라벨. DELTA=직전 힛과의 틱 간격, LATENCY=스윙→서버 인정까지 틱 */
    public enum LabelMode { NONE, DELTA, LATENCY, CUSTOM }

    public String name = "Lane";
    public boolean enabled = true;
    public Source source = Source.BOTH;
    public Direction direction = Direction.RIGHT;

    public int x = 20, y = 100;
    public int length = 200, thickness = 10;
    public int noteSize = 4;
    public int scrollMs = 1000;
    public boolean fadeOut = false;

    public int barColor = 0x66000000;
    public int dealtColor = 0xFF55FF55;
    public int takenColor = 0xFFFF5555;
    /** 크리티컬로 때린 힛 */
    public int critColor = 0xFFFFAA00;

    public LabelMode labelMode = LabelMode.NONE;
    public String customLabel = "";

    /** 바 위에 틱 눈금(0t, 5t, 10t ...) 표시 */
    public boolean ruler = false;
    public int rulerEveryTicks = 5;

    public transient List<Entry> entries = new ArrayList<Entry>();
    public transient long lastTick = -1;

    public static class Entry {
        public final Note note;
        /** 이 인디케이터에서 직전 노트와의 틱 간격 (없으면 -1) */
        public final int delta;
        public Entry(Note note, int delta) { this.note = note; this.delta = delta; }
    }

    public boolean horizontal() { return direction == Direction.RIGHT || direction == Direction.LEFT; }
    public int w() { return horizontal() ? length : thickness; }
    public int h() { return horizontal() ? thickness : length; }

    public void accept(Note n) {
        if (source == Source.DEALT && n.type != Note.Type.DEALT) return;
        if (source == Source.TAKEN && n.type != Note.Type.TAKEN) return;
        int delta = lastTick < 0 ? -1 : (int) (n.spawnTick - lastTick);
        lastTick = n.spawnTick;
        entries.add(new Entry(n, delta));
        if (entries.size() > 64) entries.remove(0);
    }
}
