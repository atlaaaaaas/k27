package dev.k27.core;

import dev.k27.core.CombatModel.In;
import dev.k27.core.CombatModel.P;

import java.util.ArrayList;
import java.util.List;

/**
 * 트레이드/힛 타이밍 어드바이저 (순수 계산).
 *
 * 지금 관측한 상태(거리, 속도, 스프린트, 무적 남은 틱)에서 CombatModel 시뮬레이션으로 여러 후보 행동을 앞으로 N틱 돌려 보고,
 * 순 데미지(내가 준 것 - 받은 것)가 가장 큰 행동을 추천한다.
 *
 * 후보 행동
 *  - 힛 시점(delay): 바로 치기 / N틱 기다렸다 치기  (무적이 풀리는 순간, 사거리 안에 드는 순간을 자연스럽게 찾는다)
 *  - 힛 종류(sprintHit): 스프린트 힛(넉백 큼, 내 스프린트 해제 → W-탭 필요) / 스프린트를 끄고 치는 일반 힛(넉백 작음 → 콤보 유지)
 *  - 치고 난 뒤(back): 계속 추격 / 몇 틱 빠지기
 *  - 홀드(hold): 일정 틱 동안 후퇴하며 치지 않기 = 힛 셀렉트(불리한 트레이드를 거른다)
 * 상대는 "무적이 풀리고 사거리 안이면 reaction 틱 뒤에 치는 추격형"으로 가정한다.
 */
public final class Advisor {
    private Advisor() {}

    /** 관측값. 축은 "나 → 상대"가 +. */
    public static final class Obs {
        public double dist = 3.0;
        public double vMe, vOpp;
        public double vyMe, vyOpp;
        public boolean meGround = true, oppGround = true;
        public boolean meSprint, oppSprint;
        /** 내가 상대를 풀 데미지로 다시 칠 수 있기까지 / 상대가 나를 다시 칠 수 있기까지 (틱) */
        public int oppWin, myWin;
        /** 스윙→서버 확인 지연(틱) */
        public double rtt;
        // 설정
        public double reach = 3.2;
        public int oppDelay = 2, resprint = 1, horizon = 30, span = 20;
        public boolean latencyComp = true;
    }

    public enum Act { IDLE, HIT, WAIT, HOLD }

    public static final class Rec {
        public Act act = Act.IDLE;
        /** 지금부터 몇 틱 뒤에 클릭하면 되는가 (지연 보정 반영) */
        public int swingIn;
        public boolean sprintHit, needWtap, stopSprint, retreatAfter;
        /** HOLD 일 때 뒤로 물러나 있을 틱 수 */
        public int holdTicks;
        public double score, myDmg, oppDmg;
        public int myHits, oppHits, firstHit = -1, oppFirstHit = -1;
        /** FREE: 내가 먼저/상대는 못 침, TRADE: 거의 동시에 서로 맞음, RISK: 상대가 먼저 침, SELECT: 힛 셀렉트(치지 않는 쪽이 유리), OUT: 사거리 밖 */
        public String reason = "";
        /** 앞으로 span 틱 동안 내가 칠 수 있는 틱 / 상대가 나를 칠 수 있는 틱 (아무도 안 쳤을 때 기준, 사거리 포함) */
        public boolean[] meOpen = new boolean[0], oppOpen = new boolean[0];
    }

    private static final class Plan {
        int delay; boolean sprintHit; int back; boolean hold; int holdTicks;
    }

    private static final class Result {
        double my, opp; int myHits, oppHits, myFirst, oppFirst;
        java.util.List<Integer> myLog, oppLog;
    }

    /** 공중일 때 높이를 속도로 대충 추정 (KB 포물선 정점 약 1.14 블록) */
    private static double heightFromVy(double vy) { return Math.max(0.05, 1.14 - vy * vy / 0.16); }

    private static P makeMe(Obs o, int myWinEff) {
        P p = new P();
        p.x = 0; p.v = o.vMe;
        if (!o.meGround) { p.y = heightFromVy(o.vyMe); p.vy = o.vyMe; }
        p.sprint = o.meSprint;
        p.sprintCd = o.meSprint ? 0 : o.resprint;
        p.win = myWinEff;
        return p;
    }

    private static P makeOpp(Obs o, int oppWinEff) {
        P p = new P();
        p.x = o.dist; p.v = o.vOpp;
        if (!o.oppGround) { p.y = heightFromVy(o.vyOpp); p.vy = o.vyOpp; }
        p.sprint = o.oppSprint;
        p.win = oppWinEff;
        return p;
    }

    private static Result run(Obs o, Plan pl, boolean meAttacks, boolean oppAttacks, int myWinEff, int oppWinEff, double[] distTrace) {
        P me = makeMe(o, myWinEff), op = makeOpp(o, oppWinEff);
        In ia = new In(), ib = new In();
        int oppReady = 0;
        final double margin = 0.1;
        for (int t = 0; t < o.horizon; t++) {
            double dist = Math.abs(op.x - me.x);
            if (distTrace != null && t < distTrace.length) distTrace[t] = dist;

            // ---- 나
            ia.attack = false;
            if (pl != null && pl.hold && t < pl.holdTicks) {
                ia.f = -1; ia.wantSprint = false;
            } else {
                boolean retreat = pl != null && pl.back > 0 && me.firstHit >= 0 && t <= me.firstHit + pl.back;
                if (retreat) {
                    ia.f = -1; ia.wantSprint = false;
                } else {
                    ia.f = dist > o.reach - 0.4 ? 1 : 0;
                    if (pl == null || pl.sprintHit) {
                        ia.wantSprint = true;
                    } else {
                        // 일반 힛: 평소엔 달리다가, 칠 수 있게 되기 직전(다음 틱에 무적이 풀리고 사거리 근처)에만 스프린트를 끈다
                        boolean imminent = t >= pl.delay - 1 && op.win <= 1 && dist <= o.reach + 0.6;
                        ia.wantSprint = !imminent;
                    }
                }
                if (meAttacks && pl != null && t >= pl.delay && dist <= o.reach - margin) ia.attack = true;
            }

            // ---- 상대 (추격형)
            ib.f = dist > 1.5 ? 1 : 0; ib.wantSprint = true; ib.attack = false;
            if (oppAttacks && me.win <= 0 && dist <= o.reach - margin) {
                oppReady++;
                if (oppReady > o.oppDelay) { ib.attack = true; oppReady = 0; }
            } else {
                oppReady = 0;
            }

            CombatModel.step(me, ia, op, ib, o.reach, t, o.resprint, 1);
        }
        Result r = new Result();
        r.my = me.dealt; r.opp = op.dealt; r.myHits = me.hits; r.oppHits = op.hits; r.myFirst = me.firstHit; r.oppFirst = op.firstHit;
        r.myLog = me.hitLog; r.oppLog = op.hitLog;
        return r;
    }

    private static int cmp(Result a, Plan pa, Result b, Plan pb) {
        double sa = a.my - a.opp, sb = b.my - b.opp;
        if (Math.abs(sa - sb) > 1e-9) return sa > sb ? -1 : 1;
        if (Math.abs(a.opp - b.opp) > 1e-9) return a.opp < b.opp ? -1 : 1;     // 같으면 덜 맞는 쪽
        int fa = a.myFirst < 0 ? 999 : a.myFirst, fb = b.myFirst < 0 ? 999 : b.myFirst;
        if (fa != fb) return fa < fb ? -1 : 1;                                   // 그다음 더 빨리 치는 쪽
        if (pa.back != pb.back) return pa.back < pb.back ? -1 : 1;               // 같으면 단순한 쪽(빠지지 않기)
        return 0;
    }

    public static Rec recommend(Obs o) {
        int u = o.latencyComp ? (int) Math.round(o.rtt / 2.0) : 0;
        int myWinEff = Math.max(0, o.myWin - u), oppWinEff = Math.max(0, o.oppWin - u);

        List<Plan> plans = new ArrayList<Plan>();
        for (int sp = 0; sp < 2; sp++) {
            for (int d = 0; d <= 12; d++) {
                for (int b = 0; b < 2; b++) {
                    Plan p = new Plan(); p.sprintHit = sp == 0; p.delay = d; p.back = b == 0 ? 0 : 4; plans.add(p);
                }
            }
        }
        for (int h : new int[] { 4, 8, 12 }) {
            Plan p = new Plan(); p.hold = true; p.holdTicks = h; p.delay = h; p.sprintHit = true; plans.add(p);
        }

        // 힛 셀렉트(홀드)는 "치는 쪽 최선"보다 순 데미지가 1 이상 좋을 때만 채택 (사소한 차이로 깜빡이지 않게)
        Plan best = null, bestHold = null; Result bestR = null, bestHoldR = null;
        for (Plan p : plans) {
            Result r = run(o, p, true, true, myWinEff, oppWinEff, null);
            if (p.hold) {
                if (bestHold == null || cmp(r, p, bestHoldR, bestHold) < 0) { bestHold = p; bestHoldR = r; }
            } else if (best == null || cmp(r, p, bestR, best) < 0) {
                best = p; bestR = r;
            }
        }
        boolean useHold = bestHoldR != null && (bestHoldR.my - bestHoldR.opp) - (bestR.my - bestR.opp) >= 0.99;
        boolean avoidsHit = useHold && bestR.oppHits >= 1;   // 치는 쪽 최선은 맞는 쪽이었는가
        if (useHold) { best = bestHold; bestR = bestHoldR; }

        Rec rec = new Rec();
        rec.score = bestR.my - bestR.opp; rec.myDmg = bestR.my; rec.oppDmg = bestR.opp;
        rec.myHits = bestR.myHits; rec.oppHits = bestR.oppHits; rec.firstHit = bestR.myFirst; rec.oppFirstHit = bestR.oppFirst;

        // 아무도 치지 않을 때의 거리 변화로 앞으로의 "칠 수 있는 틱" 띠를 만든다
        double[] dt = new double[o.span];
        run(o, null, false, false, myWinEff, oppWinEff, dt);
        rec.meOpen = new boolean[o.span]; rec.oppOpen = new boolean[o.span];
        for (int t = 0; t < o.span; t++) {
            boolean inReach = dt[t] <= o.reach;
            rec.meOpen[t] = inReach && t >= oppWinEff;
            rec.oppOpen[t] = inReach && t >= myWinEff;
        }

        if (best.hold && (bestR.myFirst < 0 || bestR.myFirst >= best.holdTicks)) {
            rec.act = Act.HOLD;
            rec.reason = avoidsHit ? "SELECT" : "SPACE";   // SELECT: 불리한 트레이드를 거른다 / SPACE: 거리를 두고 상대가 오게 한다
            rec.retreatAfter = true;
            rec.holdTicks = best.holdTicks;
        } else if (bestR.myFirst < 0) {
            rec.act = Act.HOLD;
            rec.reason = "OUT";
        } else {
            rec.swingIn = Math.max(0, bestR.myFirst - u);
            rec.act = rec.swingIn == 0 ? Act.HIT : Act.WAIT;
            if (rec.swingIn > o.span) rec.act = Act.HOLD;   // 막대에 보이는 범위 안에 칠 기회가 없으면 기다리라는 말이 의미 없음
            rec.sprintHit = best.sprintHit;
            rec.needWtap = best.sprintHit && !o.meSprint;
            rec.stopSprint = !best.sprintHit && o.meSprint;
            rec.retreatAfter = best.back > 0;
            if (rec.act == Act.HOLD) rec.reason = bestR.oppFirst >= 0 ? "RISK" : "OUT";
            else if (bestR.oppFirst >= 0 && bestR.oppFirst < bestR.myFirst - 1) rec.reason = "RISK";
            else if (bestR.oppFirst >= 0 && bestR.oppFirst <= bestR.myFirst + 1) rec.reason = "TRADE";
            else rec.reason = "FREE";
        }
        return rec;
    }

    /** 화면 깜빡임 방지용: 같은 조언인지 (숫자 세부는 무시) */
    public static boolean sameAdvice(Rec a, Rec b) {
        if (a == null || b == null) return a == b;
        boolean aHit = a.act == Act.HIT || a.act == Act.WAIT, bHit = b.act == Act.HIT || b.act == Act.WAIT;
        if (aHit != bHit || (!aHit && a.act != b.act)) return false;
        return a.sprintHit == b.sprintHit && a.needWtap == b.needWtap && a.stopSprint == b.stopSprint && a.reason.equals(b.reason);
    }

    /** 검증용: 같은 종류의 힛으로 계속 추격했을 때 내가 힛을 넣는 틱들 */
    public static java.util.List<Integer> chain(Obs o, boolean sprintHit, int delay) {
        Plan p = new Plan(); p.sprintHit = sprintHit; p.delay = delay;
        return run(o, p, true, false, 0, Math.max(0, o.oppWin), null).myLog;
    }

    /** 에디터 미리보기용 가짜 추천: 시간이 지나며 여러 상황이 돌아가며 나온다 */
    public static Rec preview(long nanos) {
        double t = nanos / 1e9;
        int phase = (int) (t / 2.5) % 4;
        Rec r = new Rec();
        int span = 20;
        r.meOpen = new boolean[span]; r.oppOpen = new boolean[span];
        int meStart = 3 + (int) (2 * Math.sin(t)), oppStart = 6 + (int) (3 * Math.cos(t * 0.8));
        for (int i = 0; i < span; i++) { r.meOpen[i] = i >= meStart && i < 16; r.oppOpen[i] = i >= oppStart && i < 18; }
        switch (phase) {
            case 0: r.act = Act.HIT; r.swingIn = 0; r.reason = "FREE"; r.sprintHit = true; break;
            case 1: r.act = Act.WAIT; r.swingIn = meStart; r.reason = "TRADE"; r.stopSprint = true; break;
            case 2: r.act = Act.WAIT; r.swingIn = meStart; r.reason = "FREE"; r.needWtap = true; r.sprintHit = true; break;
            default: r.act = Act.HOLD; r.reason = "SELECT"; r.retreatAfter = true; r.holdTicks = 6; break;
        }
        r.firstHit = r.swingIn;
        return r;
    }
}
