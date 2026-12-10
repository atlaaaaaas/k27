package dev.k27.core;

/** 성공한(서버가 인정한) 힛 1회. 여러 인디케이터가 같은 Note 를 공유한다. */
public class Note {
    public enum Type { DEALT, TAKEN }

    public final Type type;
    /** DEALT 만 의미 있음: 크리티컬 조건(낙하 중)에서 때린 힛 */
    public final boolean critical;
    /** DEALT 만 의미 있음: 스프린트 중에 때린 힛 (1.8 에서 추가 넉백이 붙는 힛) */
    public final boolean sprint;
    public long spawnNanos;
    public long spawnTick;
    /** DEALT 만: 스윙 → 서버 인정까지 걸린 틱 (없으면 -1) */
    public int latencyTicks = -1;
    /** 힛 순간 수평 속도(블록/틱). 넉백 세기의 근사치 (TAKEN: 내 속도, DEALT: 상대 속도, 모르면 -1) */
    public double kb = -1;
    /** DEALT 만: 스윙(공격 입력)이 일어난 클라이언트 틱 (모르면 -1) */
    public long swingTick = -1;
    /** 힛 순간 상대와의 거리(블록). 모르면 -1 (DEALT: 스윙 시점, TAKEN: 받은 시점) */
    public double dist = -1;

    public Note(Type type, boolean critical) {
        this(type, critical, false);
    }

    public Note(Type type, boolean critical, boolean sprint) {
        this.type = type;
        this.critical = critical;
        this.sprint = sprint;
    }
}
