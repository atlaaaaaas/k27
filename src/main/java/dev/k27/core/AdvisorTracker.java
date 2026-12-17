package dev.k27.core;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.indicator.Indicator;
import net.minecraft.entity.Entity;

/**
 * 매 틱 내 상태와 상대 상태를 관측해서 Advisor 에 넣고, 추천을 화면용으로 안정화한다.
 * 어드바이저 모듈이 없거나 꺼져 있으면 계산하지 않는다.
 */
public final class AdvisorTracker {
    private AdvisorTracker() {}

    /** 지금 화면에 보여줄 추천 (없으면 null) */
    public static Advisor.Rec rec;
    public static long lastRecNanos = 0;

    private static Advisor.Rec pending;
    private static int pendingCount;
    private static boolean have;
    private static double pmx, pmy, pmz, pox, poy, poz, vMe, vOpp, vyMe, vyOpp;
    private static int lastMyHurt, lastOppHurt;

    public static void reset() {
        rec = null; pending = null; pendingCount = 0; have = false; lastMyHurt = lastOppHurt = 0;
    }

    private static Indicator cfg() {
        if (K27Mod.config == null) return null;
        for (Indicator i : K27Mod.config.indicators) {
            if (i.kind == Indicator.Kind.ADVISOR && i.enabled) return i;
        }
        return null;
    }

    public static void onTick() {
        Indicator c = cfg();
        if (c == null || !Mc.inWorld()) { reset(); return; }
        Entity me = Mc.player();
        Entity opp = SpacingTracker.opponent();
        if (opp == null) opp = Mc.nearestPlayer(6.0);   // 아직 아무도 안 쳤어도 가까운 플레이어를 상대로 본다
        if (opp == null || Mc.dist(me, opp) > 10) { reset(); return; }

        double mx = Mc.x(me), my = Mc.y(me), mz = Mc.z(me), ox = Mc.x(opp), oy = Mc.y(opp), oz = Mc.z(opp);
        double dx = ox - mx, dz = oz - mz, len = Math.sqrt(dx * dx + dz * dz);
        double ux = len > 1e-6 ? dx / len : 1, uz = len > 1e-6 ? dz / len : 0;   // 나 → 상대 방향
        if (have) {
            vMe += (((mx - pmx) * ux + (mz - pmz) * uz) - vMe) * 0.6;
            vOpp += (((ox - pox) * ux + (oz - poz) * uz) - vOpp) * 0.6;
            vyMe += ((my - pmy) - vyMe) * 0.6;
            vyOpp += ((oy - poy) - vyOpp) * 0.6;
        }
        pmx = mx; pmy = my; pmz = mz; pox = ox; poy = oy; poz = oz; have = true;

        Advisor.Obs o = new Advisor.Obs();
        o.dist = Mc.dist(me, opp);
        o.vMe = vMe; o.vOpp = vOpp; o.vyMe = vyMe; o.vyOpp = vyOpp;
        o.meGround = Mc.onGround(me); o.oppGround = Mc.onGround(opp);
        o.meSprint = Mc.sprinting(me); o.oppSprint = Mc.sprinting(opp);
        o.myWin = Mc.hurt(me); o.oppWin = Mc.hurt(opp);
        o.rtt = TradeTracker.rttTicks();
        o.reach = c.advReach / 100.0; o.oppDelay = c.advOppDelay; o.resprint = c.advResprint;
        o.horizon = c.advHorizon; o.span = c.advSpan; o.latencyComp = c.advLatencyComp;

        // 새 힛이 들어온 틱(피격 모션이 늘어남)에는 상황이 완전히 바뀌므로 지연 없이 바로 갱신
        boolean newHit = o.myWin > lastMyHurt || o.oppWin > lastOppHurt;
        lastMyHurt = o.myWin; lastOppHurt = o.oppWin;

        Advisor.Rec next = Advisor.recommend(o);
        if (rec == null || newHit || Advisor.sameAdvice(rec, next)) {
            rec = next; pending = null; pendingCount = 0;
        } else {
            // 조언이 바뀌려면 2틱 연속으로 같은 새 조언이 나와야 한다. 그동안은 이전 조언을 유지하고 타임라인과 카운트다운만 갱신.
            if (pending != null && Advisor.sameAdvice(pending, next)) pendingCount++; else { pending = next; pendingCount = 1; }
            if (pendingCount >= 2) {
                rec = next; pending = null; pendingCount = 0;
            } else {
                rec.meOpen = next.meOpen; rec.oppOpen = next.oppOpen;
                if (rec.act == Advisor.Act.WAIT) {
                    rec.swingIn = Math.max(0, rec.swingIn - 1);
                    if (rec.swingIn == 0) rec.act = Advisor.Act.HIT;
                }
            }
        }
        lastRecNanos = System.nanoTime();
    }
}
