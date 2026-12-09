package dev.k27.core;

/** 성공한(서버가 인정한) 힛 1회. 여러 인디케이터가 같은 Note 를 공유한다. */
public class Note {
    public enum Type { DEALT, TAKEN }

    public final Type type;
    /** DEALT 만 의미 있음: 크리티컬 조건(낙하 중)에서 때린 힛 */
    public final boolean critical;
    public long spawnNanos;
    public long spawnTick;
    /** DEALT 만: 스윙 → 서버 인정까지 걸린 틱 (없으면 -1) */
    public int latencyTicks = -1;

    public Note(Type type, boolean critical) {
        this.type = type;
        this.critical = critical;
    }
}
