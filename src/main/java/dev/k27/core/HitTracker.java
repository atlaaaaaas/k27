package dev.k27.core;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.config.K27Config;
import dev.k27.indicator.Indicator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 성공한 힛만 기록한다.
 *  - TAKEN : 내 hurtTime 이 증가한 틱
 *  - DEALT : 공격 훅에서 스윙을 기록해 두고, 대상의 hurtTime 이 증가하면(= 서버가 데미지를 인정) 그때 노트 생성.
 *            인정되지 않은 스윙(고스트/무적 프레임)은 아무것도 표시하지 않고 버린다.
 *  - 크리티컬 여부는 공격 시점의 플레이어 상태로 판정 (바닐라 1.8.9 조건과 동일).
 */
public final class HitTracker {
    private HitTracker() {}

    public static long tick = 0;

    private static int lastHurt = 0;
    private static final List<Pending> pending = new ArrayList<Pending>();

    private static final class Pending {
        final LivingEntity target;
        final boolean critical, sprint;
        final long startTick;
        final double dist;
        int lastHurt;

        Pending(LivingEntity t, boolean crit, boolean sprint, long st, double dist) {
            this.target = t; this.critical = crit; this.sprint = sprint; this.startTick = st; this.dist = dist;
            this.lastHurt = Mc.hurtTime(t);
        }
    }

    /** 실제 힛: 레인에 전달하고 트레이드 게이지 계산에도 반영 */
    public static void dispatch(Note n) {
        dispatchVisual(n);
        TradeTracker.onHit(n);
    }

    private static final double KB_MIN = 0.08;
    private static final List<KbWait> kbWait = new ArrayList<KbWait>();

    private static final class KbWait {
        final Note note;
        final Entity entity;
        int left = 3;
        KbWait(Note n, Entity e) { note = n; entity = e; }
    }

    /**
     * 힛 + 넉백 측정. 힛 애니메이션 패킷과 속도 패킷이 한 틱 어긋나 도착할 수 있어서,
     * 속도가 아직 안 보이면 레인에는 즉시 표시하되 트레이드 계산은 속도가 보일 때까지(최대 2틱) 미룬다.
     * 끝까지 안 보이면 넉백 미상(-1)으로 처리해 가중치에 영향을 주지 않는다.
     */
    private static void dispatchWithKb(Note n, Entity e) {
        n.kb = Mc.hSpeed(e);
        if (n.kb >= KB_MIN) { dispatch(n); return; }
        dispatchVisual(n);
        kbWait.add(new KbWait(n, e));
    }

    /** 레인에만 표시 (트레이드 계산에는 반영하지 않음) - 에디터 데모용 */
    public static void dispatchVisual(Note n) {
        n.spawnNanos = System.nanoTime();
        n.spawnTick = tick;
        K27Config c = K27Mod.config;
        if (c == null) return;
        for (Indicator i : c.indicators) i.accept(n);
    }

    /** 플레이어가 엔티티를 공격할 때 (공격 처리 직전 상태로 크리티컬 판정) */
    public static void onAttack(PlayerEntity player, Entity target) {
        if (!(target instanceof LivingEntity) || K27Mod.config == null) return;
        pending.add(new Pending((LivingEntity) target, Mc.isCritical(player), Mc.isSprinting(player), tick, Mc.dist(player, target)));
    }

    /** 매 클라이언트 틱 끝 */
    public static void onTick() {
        tick++;
        K27Config c = K27Mod.config;
        if (c == null || !Mc.inWorld()) { pending.clear(); kbWait.clear(); lastHurt = 0; TradeTracker.reset(); SpacingTracker.reset(); SpeedTracker.onTick(); AdvisorTracker.onTick(); return; }

        // 받은 힛
        int h = Mc.hurtTime(Mc.player());
        if (h > lastHurt) {
            Note t = new Note(Note.Type.TAKEN, false);
            t.dist = SpacingTracker.onTaken();
            dispatchWithKb(t, Mc.player());
        }
        lastHurt = h;

        // 때린 힛: 서버 인정 확인
        List<Entity> confirmed = new ArrayList<Entity>();
        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (confirmed.contains(p.target)) { it.remove(); continue; } // 한 번의 데미지에 스윙 여러 개가 겹친 경우 하나만 인정
            int th = Mc.hurtTime(p.target);
            if (th > p.lastHurt) {
                Note n = new Note(Note.Type.DEALT, p.critical, p.sprint);
                n.latencyTicks = (int) (tick - p.startTick);
                n.swingTick = p.startTick;
                n.dist = p.dist;
                SpacingTracker.setOpponent(p.target);
                dispatchWithKb(n, p.target);
                confirmed.add(p.target);
                it.remove();
            } else if (tick - p.startTick > c.confirmTimeoutTicks) {
                it.remove(); // 인정 안 됨 → 표시하지 않음
            } else {
                p.lastHurt = th;
            }
        }

        // 넉백 측정을 기다리던 힛 처리
        Iterator<KbWait> kit = kbWait.iterator();
        while (kit.hasNext()) {
            KbWait w = kit.next();
            double v = Mc.hSpeed(w.entity);
            if (v >= KB_MIN || --w.left <= 0) {
                w.note.kb = v >= KB_MIN ? v : -1;
                TradeTracker.onHit(w.note);
                kit.remove();
            }
        }

        SpacingTracker.onTick();
        SpeedTracker.onTick();
        AdvisorTracker.onTick();
        TradeTracker.onTick(tick);
        if (!TradeTracker.inFight) SpacingTracker.reset();
    }
}
