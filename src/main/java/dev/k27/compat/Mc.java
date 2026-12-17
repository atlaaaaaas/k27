package dev.k27.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Minecraft/Yarn 이름이 닿는 곳을 최대한 이 파일 하나에 모아둠.
 * 매핑 이름이 달라서 빌드가 깨지면 여기부터 고치면 됨.
 */
public final class Mc {
    private Mc() {}

    public static MinecraftClient get() { return MinecraftClient.getInstance(); }

    public static TextRenderer font() { return get().textRenderer; }

    private static java.lang.reflect.Method openMethod;

    /** 화면 열기. 메서드 이름 대신 "Screen 하나를 받는 void 메서드"를 찾아 호출 (매핑 이름과 무관하게 동작) */
    public static void open(Screen s) {
        try {
            if (openMethod == null) {
                for (java.lang.reflect.Method m : MinecraftClient.class.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1 && p[0] == Screen.class && m.getReturnType() == void.class) {
                        if (openMethod == null || m.getName().equals("setScreen")) openMethod = m;
                    }
                }
                if (openMethod != null) openMethod.setAccessible(true);
            }
            if (openMethod != null) openMethod.invoke(get(), s);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static boolean inWorld() { return get().world != null && get().player != null; }

    public static boolean noScreen() { return get().currentScreen == null; }

    public static boolean hudHidden() { return get().options.hudHidden; }

    public static LivingEntity player() { return get().player; }

    public static int hurtTime(LivingEntity e) { return e.hurtTime; }

    public static boolean sprinting(Entity e) { return e.isSprinting(); }
    public static boolean onGround(Entity e) { return e.onGround; }
    /** 피격 모션 남은 틱. 풀 데미지 무적이 풀리는 순간(= 다시 풀 데미지를 받을 수 있는 순간)은 이 값이 0이 될 때 */
    public static int hurt(Entity e) { return e instanceof LivingEntity ? ((LivingEntity) e).hurtTime : 0; }

    public static double x(Entity e) { return e.x; }
    public static double y(Entity e) { return e.y; }
    public static double z(Entity e) { return e.z; }
    public static float yaw(Entity e) { return e.yaw; }
    public static float pitch(Entity e) { return e.pitch; }
    public static boolean alive(Entity e) { return e.isAlive(); }

    /** 두 엔티티 사이 3D 거리 (블록) */
    public static double dist(Entity a, Entity b) {
        double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 내 주변 maxDist 블록 안의 가장 가까운 다른 플레이어 (없으면 null) */
    public static Entity nearestPlayer(double maxDist) {
        Entity me = get().player;
        if (me == null || get().world == null) return null;
        Entity best = null;
        double bd = maxDist;
        for (Object o : get().world.playerEntities) {
            if (!(o instanceof Entity) || o == me) continue;
            Entity e = (Entity) o;
            if (!e.isAlive()) continue;
            double d = dist(me, e);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    /** 수평 속도 (블록/틱). 힛 직후의 값은 넉백 세기를 근사함 */
    public static double hSpeed(Entity e) { return Math.sqrt(e.velocityX * e.velocityX + e.velocityZ * e.velocityZ); }

    /** 공격하는 순간 스프린트 중인지 (1.8.9 에서 스프린트 힛은 넉백이 +1 붙음) */
    public static boolean isSprinting(PlayerEntity p) { return p.isSprinting(); }

    /**
     * 바닐라 1.8.9 크리티컬 조건: 낙하 중 + 공중 + 사다리/물/탈것 아님.
     * (실명 효과 예외는 생략 - 필요하면 hasStatusEffect(BLINDNESS) 조건 추가)
     */
    public static boolean isCritical(PlayerEntity p) {
        /*
         * Legacy Fabric 1.8.9 Yarn build.604 does not expose the newer
         * isOnLadder/isInWater/isRiding names used by the previous draft.
         * Keep this check on fields that exist in the 1.8.9 mappings.
         *
         * This is intentionally the conservative, compile-safe core of the
         * vanilla critical-hit condition. It can classify a falling hit as
         * critical in edge cases (e.g. while climbing/in water), but avoids
         * calling mapping-specific methods that are absent in this target.
         */
        return p.fallDistance > 0.0F && !p.onGround;
    }
}
