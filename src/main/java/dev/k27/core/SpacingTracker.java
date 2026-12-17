package dev.k27.core;

import dev.k27.compat.Mc;
import net.minecraft.entity.Entity;

/** 이번 교전의 상대를 정하고, 매 틱 위치를 Spacing 에 넣어준다. */
public final class SpacingTracker {
    private SpacingTracker() {}

    private static Entity opponent;

    /** 현재 교전 상대 (없으면 null) */
    public static Entity opponent() { return valid() ? opponent : null; }

    /** 내가 힛을 인정받은 대상이 이번 교전의 상대 */
    public static void setOpponent(Entity e) {
        if (e != null && e != Mc.player()) opponent = e;
    }

    /** 받은 힛: 상대를 아직 모르면 가까운 플레이어를 상대로 추정. 상대와의 거리(블록), 모르면 -1 */
    public static double onTaken() {
        if (!valid()) opponent = Mc.nearestPlayer(6.0);
        return opponent != null ? Mc.dist(Mc.player(), opponent) : -1;
    }

    private static boolean valid() {
        return opponent != null && Mc.alive(opponent) && Mc.player() != null && Mc.dist(Mc.player(), opponent) <= 14;
    }

    public static void onTick() {
        if (!Mc.inWorld() || !valid()) { opponent = null; Spacing.clear(); return; }
        Entity me = Mc.player();
        Spacing.step(Mc.dist(me, opponent), Mc.x(me), Mc.z(me), Mc.x(opponent), Mc.z(opponent));
    }

    public static void reset() {
        opponent = null;
        Spacing.clear();
    }
}
