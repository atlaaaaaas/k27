package dev.k27.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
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

    public static void open(Screen s) { get().openScreen(s); }

    public static boolean inWorld() { return get().world != null && get().player != null; }

    public static boolean noScreen() { return get().currentScreen == null; }

    public static boolean hudHidden() { return get().options.hudHidden; }

    public static LivingEntity player() { return get().player; }

    public static int hurtTime(LivingEntity e) { return e.hurtTime; }

    /**
     * 바닐라 1.8.9 크리티컬 조건: 낙하 중 + 공중 + 사다리/물/탈것 아님.
     * (실명 효과 예외는 생략 - 필요하면 hasStatusEffect(BLINDNESS) 조건 추가)
     */
    public static boolean isCritical(PlayerEntity p) {
        return p.fallDistance > 0.0F && !p.onGround && !p.isClimbing() && !p.isTouchingWater() && p.vehicle == null;
    }
}
