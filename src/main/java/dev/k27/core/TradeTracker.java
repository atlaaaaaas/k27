package dev.k27.core;

import dev.k27.K27Mod;
import dev.k27.config.K27Config;
import dev.k27.indicator.Indicator;

import java.util.ArrayDeque;

/**
 * 트레이드 우세 계산. 힛의 크기가 아니라 "힛이 오가는 흐름"과 "누가 공간을 쥐고 있는지"를 본다.
 *
 *  1) 모멘텀: 내 힛율/상대 힛율의 순흐름(빠른 평균 - 느린 평균). 최근에 어느 쪽으로 기울고 있는지(가속도).
 *  2) 콤보 지속 가능성: 같은 교전 안에서 각 쪽의 힛 간격(최근 5개)으로 계산.
 *       alive  = 마지막 힛 이후 경과가 평소 간격 범위 안인가 (넘으면 6틱에 걸쳐 0으로)
 *       speed  = 간격이 10틱(1.8 무적 프레임 간격) 이하면 1, 20틱이면 0
 *       steady = 간격이 일정할수록 1
 *     지속 가능성 = alive * speed * steady  (표본이 부족하면 NaN = 중립)
 *  3) 위치/거리: Spacing 의 pressure(누가 전진/압박하는가, 넉백 포함)를 기본 값에 w*pressure 만큼 더한다(중립이면 0).
 *     w = Spacing% * gate(거리 신뢰도). 힛 자체도 리치가 길수록(2~3블록) 가중치를 소폭 더 준다.
 *  4) 넉백(적극 반영): 힛 순간의 수평 속도(0.9 블록/틱 ≈ 1.0)로
 *       - 각 힛의 가중치를 조정하고 (Knockback% 가 클수록 폭이 큼)
 *       - 최근 힛들의 평균 넉백 세기 차이(내가 준 것 - 내가 받은 것)를 게이지에 직접 더한다.
 *     스프린트/W-tap 으로 강한 넉백을 주고받는 쪽이 유리하다는 점을 반영.
 *  인식 속도(Recognition): 평균 창과 게이지 평활 시간을 이 비율만큼 줄인다 (100% = 기준, 클수록 민감).
 *  5) 지연 보정: 내 힛의 간격 통계는 서버 확인 시각이 아니라 스윙 시각으로 계산(네트워크 지터 제거).
 *
 * 시간 단위는 게임 틱(50ms).
 */
public final class TradeTracker {
    private TradeTracker() {}

    /** 이 간격(틱)을 넘으면 같은 콤보로 보지 않음 */
    public static final int MAX_GAP = 25;
    private static final Indicator FALLBACK = new Indicator();
    static { FALLBACK.kind = Indicator.Kind.TRADE; }

    private static final class Side {
        long last = -1;          // 간격 계산용 시각 (지연 보정 ON 이면 내 쪽은 스윙 시각)
        long lastConfirm = -1;   // 마지막으로 힛이 "확인된" 틱 (경과 시간 계산용)
        final ArrayDeque<Integer> gaps = new ArrayDeque<Integer>();

        void reset() { last = -1; lastConfirm = -1; gaps.clear(); }

        void record(long stamp, long confirm) {
            if (last >= 0) {
                long g = stamp - last;
                if (g > MAX_GAP) {
                    gaps.clear();
                } else if (g >= 1) {
                    gaps.addLast((int) g);
                    while (gaps.size() > 5) gaps.removeFirst();
                }
            }
            last = stamp;
            lastConfirm = confirm;
        }

        double mean() {
            double s = 0;
            for (int g : gaps) s += g;
            return s / gaps.size();
        }

        double sd(double mean) {
            double s = 0;
            for (int g : gaps) s += (g - mean) * (g - mean);
            return Math.sqrt(s / gaps.size());
        }
    }

    private static final Side mine = new Side(), opp = new Side();
    private static double fastMine, slowMine, fastOpp, slowOpp; // 감쇠 힛율 (hits/tick)
    private static double kbNumMine, kbDenMine, kbNumOpp, kbDenOpp; // 감쇠된 넉백 세기 합/개수
    private static long lastEventTick = -1;
    private static double rtt;
    private static boolean rttInit;

    /** -1(불리) .. 1(유리) 평활된 게이지 값 */
    public static double gauge;
    /** -1 .. 1 : 최근 흐름이 내 쪽으로 기우는 정도 (가속도) */
    public static double momentum;
    /** 0 .. 1 콤보 지속 가능성 (표본 부족이면 NaN) */
    public static double pMine = Double.NaN, pOpp = Double.NaN;
    /** 현재 교전에서의 힛 간격 평균/표준편차(틱). 표본 부족이면 NaN */
    public static double mineMean = Double.NaN, mineSd = Double.NaN, oppMean = Double.NaN, oppSd = Double.NaN;
    public static long lastEventNanos = 0;
    /** -1 .. 1 : 최근 넉백 세기 우위 (+ = 내가 더 강하게 날림) */
    public static double kbAdv;
    /** 교전 중인지: 마지막 힛 이후 tradeResetTicks 이내. 아니면 게이지는 중앙(0)에 머문다 */
    public static boolean inFight = false;

    private static Indicator cfg() {
        K27Config c = K27Mod.config;
        if (c != null) {
            for (Indicator i : c.indicators) if (i.kind == Indicator.Kind.TRADE) return i;
        }
        return FALLBACK;
    }

    /** 지연 보정 사용 여부 (예측 구간 표시에서도 참조) */
    public static boolean compActive() { return cfg().tradeLatencyComp; }

    /** 스윙→서버 확인까지의 평활된 지연(틱). 아직 측정 전이면 0 */
    public static double rttTicks() { return rttInit ? rtt : 0; }

    public static void reset() {
        mine.reset(); opp.reset();
        fastMine = slowMine = fastOpp = slowOpp = 0;
        kbNumMine = kbDenMine = kbNumOpp = kbDenOpp = 0;
        lastEventTick = -1;
        gauge = momentum = kbAdv = 0;
        inFight = false;
        rtt = 0; rttInit = false;
        pMine = pOpp = mineMean = mineSd = oppMean = oppSd = Double.NaN;
    }

    private static double weight(Note n, Indicator c) {
        double w = 1;
        double kbw = c.tradeKbPct / 100.0;
        if (n.kb >= 0 && kbw > 0) {
            w += kbw * (kbStrength(n) - 0.5);   // 100% 에서 0.5(약한 넉백) ~ 1.75(강한 넉백)
            w = Math.max(0.3, w);
        }
        double sp = c.tradeSpacingPct / 100.0;
        if (n.dist >= 0 && sp > 0) {
            double rf = Math.max(0, Math.min(1, n.dist - 2.0)); // 리치 끝(3블록)에 가까운 힛일수록
            w *= 1 + 0.5 * sp * rf;
        }
        return w;
    }

    /** 넉백 세기 0..1.5 (0.9 블록/틱 ≈ 스프린트 힛 = 1.0) */
    private static double kbStrength(Note n) {
        return Math.max(0, Math.min(1.5, n.kb / 0.9));
    }

    /** 인식 속도 배율 (1.0 = 기준) */
    private static double speed(Indicator c) { return Math.max(0.5, c.tradeSpeedPct / 100.0); }

    /** 평균 창 길이(틱): {빠른, 느린}. 느린 창은 항상 빠른 창보다 충분히 길게 유지 */
    private static double[] windows(Indicator c) {
        double s = speed(c);
        double tf = Math.max(1, c.tradeFastMs / 50.0 / s);
        double ts = Math.max(tf * 1.5, c.tradeSlowMs / 50.0 / s);
        return new double[] { tf, ts };
    }

    public static void onHit(Note n) {
        Indicator c = cfg();
        long now = n.spawnTick;
        if (lastEventTick >= 0 && now - lastEventTick > c.tradeResetTicks) { mine.reset(); opp.reset(); }
        lastEventTick = now;
        lastEventNanos = System.nanoTime();

        if (n.type == Note.Type.DEALT && n.latencyTicks >= 0) {
            rtt = rttInit ? rtt + (n.latencyTicks - rtt) * 0.25 : n.latencyTicks;
            rttInit = true;
        }

        double w = weight(n, c);
        double[] win = windows(c);
        double tf = win[0], ts = win[1];
        if (n.kb >= 0) {
            double k = kbStrength(n);
            if (n.type == Note.Type.DEALT) { kbNumMine += k; kbDenMine += 1; }
            else { kbNumOpp += k; kbDenOpp += 1; }
        }
        if (n.type == Note.Type.DEALT) {
            long stamp = c.tradeLatencyComp && n.swingTick >= 0 ? n.swingTick : now;
            mine.record(stamp, now);
            fastMine += w / tf; slowMine += w / ts;
        } else {
            opp.record(now, now);
            fastOpp += w / tf; slowOpp += w / ts;
        }
    }

    public static void onTick(long now) {
        Indicator c = cfg();
        double[] win = windows(c);
        double sp = speed(c);
        double df = Math.exp(-1.0 / win[0]), ds = Math.exp(-1.0 / win[1]);
        fastMine *= df; fastOpp *= df; slowMine *= ds; slowOpp *= ds;
        kbNumMine *= df; kbDenMine *= df; kbNumOpp *= df; kbDenOpp *= df;

        // 교전 종료: 힛이 tradeResetTicks 동안 없으면 통계를 완전히 비우고 게이지를 중앙으로 되돌림
        inFight = lastEventTick >= 0 && now - lastEventTick <= c.tradeResetTicks;
        if (!inFight) {
            if (lastEventTick >= 0) {
                mine.reset(); opp.reset();
                fastMine = slowMine = fastOpp = slowOpp = 0;
                kbNumMine = kbDenMine = kbNumOpp = kbDenOpp = 0;
                lastEventTick = -1;
            }
            momentum = 0;
            kbAdv = 0;
            pMine = pOpp = mineMean = mineSd = oppMean = oppSd = Double.NaN;
            gauge += (0 - gauge) * (1 - Math.exp(-sp / 2.0));
            return;
        }

        // 1) 모멘텀 (hits/sec 단위, 약 1.5 hits/s 차이를 만점으로)
        double netFast = (fastMine - fastOpp) * 20, netSlow = (slowMine - slowOpp) * 20;
        // 교전이 멈추면 빠른 평균이 느린 평균보다 먼저 0 으로 줄어 모멘텀이 반대로 뒤집혀 보이므로,
        // 조용한 시간이 길어질수록(15틱 이후) 모멘텀을 0 으로 서서히 줄인다.
        double fade = Math.max(0, Math.min(1, 1 - ((now - lastEventTick) - 15) / Math.max(1.0, c.tradeResetTicks)));
        momentum = Math.tanh((netFast - netSlow) / 1.5) * fade;

        // 2) 콤보 지속 가능성
        pMine = prob(mine, now, c);
        pOpp = prob(opp, now, c);
        mineMean = stat(mine, c, true);  mineSd = stat(mine, c, false);
        oppMean = stat(opp, c, true);    oppSd = stat(opp, c, false);

        // 3) 게이지 = 흐름 기반 값에 위치/거리 압박을 섞음
        double pd = (Double.isNaN(pMine) ? 0 : pMine) - (Double.isNaN(pOpp) ? 0 : pOpp);
        double r = c.tradeReactionPct / 100.0;
        // 콤보 표본이 아직 없는 교전 초반에는 콤보 항을 0 으로 두지 않고 비중에서 빼서,
        // 흐름(모멘텀) 신호가 절반으로 줄지 않게 한다 (초반 인식 속도 개선).
        double avail = Double.isNaN(pMine) && Double.isNaN(pOpp) ? 0 : 1;
        double den = r + (1 - r) * avail;
        double base = den < 1e-6 ? 0 : (r * momentum + (1 - r) * avail * pd) / den;
        // 위치가 중립(압박 0)이면 힛 흐름 신호는 그대로 두고, 압박이 있을 때만 +- 로 가감한다.
        double posW = c.tradeSpacingPct / 100.0 * Spacing.gate;

        // 넉백 우위: 최근 힛들의 평균 넉백 세기 차이. 한쪽 데이터만 있으면 반대쪽은 중간값(0.5)으로 본다.
        double avgM = kbDenMine > 0.25 ? kbNumMine / kbDenMine : Double.NaN;
        double avgO = kbDenOpp > 0.25 ? kbNumOpp / kbDenOpp : Double.NaN;
        if (Double.isNaN(avgM) && Double.isNaN(avgO)) {
            kbAdv = 0;
        } else {
            double m = Double.isNaN(avgM) ? 0.5 : avgM, o = Double.isNaN(avgO) ? 0.5 : avgO;
            kbAdv = Math.tanh((m - o) / 0.45) * fade;
        }
        double kbTerm = c.tradeKbPct / 100.0 * 0.5 * kbAdv;

        double target = Math.max(-1, Math.min(1, base + posW * Spacing.pressure + kbTerm));
        gauge += (target - gauge) * (1 - Math.exp(-sp / 3.0));
    }

    private static double stat(Side s, Indicator c, boolean mean) {
        if (s.last < 0 || s.gaps.size() < c.tradeMinSamples) return Double.NaN;
        double m = s.mean();
        return mean ? m : s.sd(m);
    }

    private static double prob(Side s, long now, Indicator c) {
        if (s.last < 0 || s.gaps.size() < c.tradeMinSamples) return Double.NaN;
        double mean = s.mean(), sd = s.sd(mean);
        double e = now - s.lastConfirm;
        double tol = mean + 2 * sd + 2;
        double alive = e <= tol ? 1 : Math.max(0, 1 - (e - tol) / 6.0);
        double speed = Math.max(0, Math.min(1, 1 - (mean - 10) / 10.0));
        double steady = Math.exp(-sd / Math.max(mean, 1) * 1.5);
        return Math.max(0, Math.min(1, alive * speed * steady));
    }

    /** 에디터 미리보기용 가짜 값: {gauge, momentum, pMine, pOpp, dist} */
    public static double[] preview(long nanos) {
        double t = nanos / 1e9;
        return new double[] { 0.85 * Math.sin(t * 0.9), 0.8 * Math.cos(t * 0.9),
                              0.55 + 0.35 * Math.sin(t * 0.9 + 1), 0.3 + 0.2 * Math.cos(t * 0.7),
                              2.6 + 1.2 * Math.sin(t * 0.6) };
    }
}
