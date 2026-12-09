package dev.k27.render;

import dev.k27.compat.Mc;
import org.lwjgl.opengl.GL11;

public final class Gfx {
    private Gfx() {}

    public static void rect(float x1, float y1, float x2, float y2, int argb) {
        float a = (argb >>> 24 & 255) / 255f;
        if (a <= 0f) return;
        float r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        // 캐시된 GL 상태와 어긋나지 않도록 attrib 로 감싼다
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(r, g, b, a);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x1, y2);
        GL11.glVertex2f(x2, y2);
        GL11.glVertex2f(x2, y1);
        GL11.glVertex2f(x1, y1);
        GL11.glEnd();
        GL11.glPopAttrib();
    }

    public static void outline(float x, float y, float w, float h, int argb) {
        rect(x, y, x + w, y + 1, argb);
        rect(x, y + h - 1, x + w, y + h, argb);
        rect(x, y + 1, x + 1, y + h - 1, argb);
        rect(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    public static void text(String s, float x, float y, int argb) {
        if ((argb >>> 24) < 8) return; // 알파가 너무 낮으면 폰트 렌더러가 불투명으로 처리함
        Mc.font().drawWithShadow(s, x, y, argb);
    }

    public static int textWidth(String s) { return Mc.font().getStringWidth(s); }

    public static int mulAlpha(int argb, float m) {
        int a = (int) ((argb >>> 24) * Math.max(0f, Math.min(1f, m)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
