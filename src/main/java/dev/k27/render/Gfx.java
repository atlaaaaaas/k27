package dev.k27.render;

import dev.k27.compat.Mc;
import org.lwjgl.opengl.GL11;

public final class Gfx {
    private Gfx() {}

    // ---- 쿼드 배치: begin → quad × N → end (같은 색 여러 장을 GL 상태 변경 1회로)
    private static boolean begin(int argb) {
        float a = (argb >>> 24 & 255) / 255f;
        if (a <= 0f) return false;
        float r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        // 캐시된 GL 상태와 어긋나지 않도록 attrib 로 감싼다
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(r, g, b, a);
        GL11.glBegin(GL11.GL_QUADS);
        return true;
    }

    private static void quad(float x1, float y1, float x2, float y2) {
        GL11.glVertex2f(x1, y2);
        GL11.glVertex2f(x2, y2);
        GL11.glVertex2f(x2, y1);
        GL11.glVertex2f(x1, y1);
    }

    private static void end() {
        GL11.glEnd();
        GL11.glPopAttrib();
    }

    public static void rect(float x1, float y1, float x2, float y2, int argb) {
        if (!begin(argb)) return;
        quad(x1, y1, x2, y2);
        end();
    }

    /** 모서리가 둥근 사각형 (행 단위 근사, 반지름은 GUI 픽셀) */
    public static void roundRect(float x, float y, float w, float h, float r, int argb) {
        r = Math.min(r, Math.min(w, h) / 2f);
        int ri = (int) Math.ceil(r);
        if (ri <= 0) { rect(x, y, x + w, y + h, argb); return; }
        if (!begin(argb)) return;
        quad(x, y + ri, x + w, y + h - ri);
        for (int i = 0; i < ri; i++) {
            float dy = r - (i + 0.5f);
            float inset = r - (float) Math.sqrt(Math.max(0f, r * r - dy * dy));
            quad(x + inset, y + i, x + w - inset, y + i + 1);
            quad(x + inset, y + h - i - 1, x + w - inset, y + h - i);
        }
        end();
    }

    public static void outline(float x, float y, float w, float h, int argb) {
        if (!begin(argb)) return;
        quad(x, y, x + w, y + 1);
        quad(x, y + h - 1, x + w, y + h);
        quad(x, y + 1, x + 1, y + h - 1);
        quad(x + w - 1, y + 1, x + w, y + h - 1);
        end();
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

    /** argb 의 RGB 를 rgb 쪽으로 t(0..1) 만큼 섞음 (알파 유지). 밝게: 0xFFFFFF, 어둡게: 0x000000 */
    public static int mix(int argb, int rgb, float t) {
        int r = (int) (((argb >> 16) & 255) * (1 - t) + ((rgb >> 16) & 255) * t);
        int g = (int) (((argb >> 8) & 255) * (1 - t) + ((rgb >> 8) & 255) * t);
        int b = (int) ((argb & 255) * (1 - t) + (rgb & 255) * t);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
