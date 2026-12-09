package dev.k27.mixin;

import dev.k27.K27Mod;
import dev.k27.compat.Mc;
import dev.k27.core.HitTracker;
import dev.k27.gui.EditorScreen;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    private static boolean k27$wasDown;

    @Inject(method = "tick", at = @At("TAIL"))
    private void k27$tick(CallbackInfo ci) {
        HitTracker.onTick();
        if (K27Mod.config == null) return;
        boolean shiftDown = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        boolean down = Keyboard.isKeyDown(K27Mod.config.openKey)
                && (!K27Mod.config.requireShift || shiftDown);
        if (down && !k27$wasDown && Mc.inWorld() && Mc.noScreen()) {
            Mc.open(new EditorScreen());
        }
        k27$wasDown = down;
    }
}
