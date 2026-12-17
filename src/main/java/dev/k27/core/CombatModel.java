package dev.k27.core;

/**
 * 1.8.9 근접 전투의 핵심 규칙을 1차원(두 플레이어를 잇는 축)으로 옮긴 순수 시뮬레이터. 마인크래프트 타입 없음.
 *
 * 옮겨온 규칙 (바닐라 1.8.9 소스 기준)
 *  - 무적 시간: 풀 데미지 힛이 들어가면 hurtResistantTime = 20. 틱마다 1씩 줄고, 10 이하가 되면 다시 풀 데미지를 받는다
 *    → 같은 대상에게 풀 데미지 힛은 최소 10틱 간격. (그 사이의 힛은 넉백/피격 모션 없음)
 *  - 넉백: 피해자 수평속도 = 속도/2 + 0.4 (공격자 반대 방향), 수직 = min(속도/2 + 0.4, 0.4)
 *  - 스프린트 힛: 피해자에게 +0.5 수평(+0.1 수직)의 추가 넉백. 공격자는 수평속도 x0.6, 스프린트가 꺼진다 (다시 달리려면 재스프린트 필요)
 *  - 이동: 지상에서 매 틱 속도 += 가속(걷기 0.098, 스프린트 0.1274), 위치 += 속도, 속도 *= 0.546.
 *          공중은 가속 0.0196(스프린트 x1.3), 마찰 0.91. 중력은 vy = (vy - 0.08) * 0.98
 *  - 크리티컬: 공격자가 공중에서 낙하 중이면 데미지 x1.5
 */
public final class CombatModel {
    private CombatModel() {}

    public static final double GROUND_FRICTION = 0.546, AIR_FRICTION = 0.91, GRAVITY = 0.08, VERTICAL_DRAG = 0.98;
    public static final double WALK_ACC = 0.098, SPRINT_ACC = 0.1274, AIR_ACC = 0.0196, AIR_SPRINT_ACC = 0.02548;
    public static final double KB_BASE = 0.4, KB_SPRINT = 0.5, KB_VY = 0.4, KB_SPRINT_VY = 0.1, ATTACKER_SLOW = 0.6;
    public static final int I_FRAMES = 10;
    public static final double CRIT = 1.5;

    /** 플레이어 한 명. 축 방향은 "나 → 상대"가 +. */
    public static final class P {
        public double x, v, y, vy;
        public boolean sprint;
        /** 스프린트가 다시 가능해지기까지 남은 틱 (스프린트 힛 후 재스프린트/W-탭 시간) */
        public int sprintCd;
        /** 이 틱 수가 지나야 다시 풀 데미지를 받을 수 있다 (0 이하 = 지금 맞을 수 있음) */
        public int win;
        public double dealt;
        public int hits, firstHit = -1;
        /** 풀 데미지 힛이 들어간 틱 기록 (검증/디버그용) */
        public final java.util.ArrayList<Integer> hitLog = new java.util.ArrayList<Integer>();

        public boolean ground() { return y <= 1e-9; }

        public P copy() {
            P p = new P();
            p.x = x; p.v = v; p.y = y; p.vy = vy; p.sprint = sprint; p.sprintCd = sprintCd; p.win = win;
            p.dealt = dealt; p.hits = hits; p.firstHit = firstHit;
            return p;
        }
    }

    /** 한 틱의 입력. f: +1 = 상대 쪽으로 전진, -1 = 후퇴, 0 = 정지 */
    public static final class In {
        public int f;
        public boolean wantSprint, attack;
    }

    private static void knock(P att, P tgt, double dir, boolean sprintHit, boolean crit, int t, int resprint) {
        att.dealt += crit ? CRIT : 1.0;
        att.hits++;
        att.hitLog.add(t);
        if (att.firstHit < 0) att.firstHit = t;
        tgt.win = I_FRAMES;
        tgt.v = tgt.v / 2 + KB_BASE * dir;
        tgt.vy = Math.min(tgt.vy / 2 + KB_VY, KB_VY);
        if (sprintHit) {
            tgt.v += KB_SPRINT * dir;
            tgt.vy += KB_SPRINT_VY;
            att.v *= ATTACKER_SLOW;
            att.sprint = false;
            att.sprintCd = Math.max(att.sprintCd, resprint);
        }
        if (tgt.y <= 0) tgt.y = 1e-6; // 넉백으로 떠오름
    }

    private static void move(P p, int f, boolean wantSprint, double axisSign, int resprint) {
        boolean wasSprint = p.sprint;
        if (p.sprintCd > 0) p.sprintCd--;
        if (f <= 0 || !wantSprint) {
            // 전진하면서 스프린트를 스스로 끈 경우(일반 힛 직전 등): 다시 달리려면 resprint 틱이 필요 (W-탭 비용)
            if (wasSprint && f > 0 && !wantSprint) p.sprintCd = Math.max(p.sprintCd, resprint);
            p.sprint = false;
        } else if (p.sprintCd == 0) {
            p.sprint = true;
        }
        double acc = p.ground() ? (p.sprint ? SPRINT_ACC : WALK_ACC) : (p.sprint ? AIR_SPRINT_ACC : AIR_ACC);
        double fr = p.ground() ? GROUND_FRICTION : AIR_FRICTION;
        p.v += acc * f * axisSign;
        p.x += p.v;
        p.v *= fr;
        p.y += p.vy;
        p.vy = (p.vy - GRAVITY) * VERTICAL_DRAG;
        if (p.y <= 0) { p.y = 0; p.vy = 0; }
        if (p.win > 0) p.win--;
    }

    /**
     * 한 틱 진행. 두 공격은 틱 시작 시점의 상태로 동시에 판정한다 (서로 같은 틱에 맞는 트레이드 가능).
     * @param a 나, @param b 상대 (b.x > a.x 가 기본이지만 넘어가도 부호로 처리)
     */
    public static void step(P a, In ia, P b, In ib, double reach, int t, int resprintA, int resprintB) {
        double dist = Math.abs(b.x - a.x);
        double sgn = b.x >= a.x ? 1 : -1;
        boolean hitA = ia.attack && dist <= reach && b.win <= 0;
        boolean hitB = ib.attack && dist <= reach && a.win <= 0;
        boolean aSprint = a.sprint, bSprint = b.sprint;
        boolean aCrit = !a.ground() && a.vy < 0, bCrit = !b.ground() && b.vy < 0;
        if (hitA) knock(a, b, sgn, aSprint, aCrit, t, resprintA);
        if (hitB) knock(b, a, -sgn, bSprint, bCrit, t, resprintB);
        move(a, ia.f, ia.wantSprint, sgn, resprintA);
        move(b, ib.f, ib.wantSprint, -sgn, resprintB);
    }
}
