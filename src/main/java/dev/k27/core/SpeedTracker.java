package dev.k27.core;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.indicator.Indicator;

/** 첫 번째 속도계 모듈의 설정(Relative / 3D)으로 내 속도를 매 틱 갱신한다. */
public final class SpeedTracker {
    private SpeedTracker() {}

    public static void onTick() {
        if (!Mc.inWorld()) { Speedometer.reset(); return; }
        boolean relative = true, vertical = false;
        if (K27Mod.config != null) {
            for (Indicator i : K27Mod.config.indicators) {
                if (i.kind == Indicator.Kind.SPEED) { relative = i.speedRelative; vertical = i.speedVertical; break; }
            }
        }
        net.minecraft.entity.Entity me = Mc.player();
        Speedometer.step(Mc.x(me), Mc.y(me), Mc.z(me), Mc.yaw(me), Mc.pitch(me), relative, vertical);
    }
}
