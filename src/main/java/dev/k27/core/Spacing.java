package dev.k27.core;

/**
 * 위치/거리 신호 (순수 계산, 마인크래프트 타입 없음).
 * 매 틱 내 좌표와 상대 좌표(수평)를 넣으면
 *  - dist     : 상대와의 거리(블록)
 *  - pressure : -1..1. 두 사람의 "서로를 향한 전진 속도"의 차이. + 이면 내가 몰아붙이는 중(내가 전진/상대가 후퇴·넉백),
 *               - 이면 내가 밀리는 중. 넉백도 속도 변화로 자연스럽게 들어온다.
 *  - gate     : 0..1. 거리가 5블록을 넘어가면 신뢰도를 줄여 9블록에서 0 (멀리서는 압박이라 부르기 어려움)
 */
public final class Spacing {
    private Spacing() {}

    public static double dist = Double.NaN, pressure = 0, gate = 0;

    private static double pmx, pmz, pox, poz, myAdv, opAdv;
    private static boolean have;

    public static void clear() {
        dist = Double.NaN; pressure = 0; gate = 0;
        have = false; myAdv = opAdv = 0;
    }

    private static double clampV(double v) { return Math.max(-1.2, Math.min(1.2, v)); }

    public static void step(double dist3d, double mx, double mz, double ox, double oz) {
        dist = dist3d;
        gate = Math.max(0, Math.min(1, 1 - (dist3d - 5) / 4.0));
        if (have) {
            double dx = ox - mx, dz = oz - mz, len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.05) {
                double ux = dx / len, uz = dz / len;
                double myV = clampV((mx - pmx) * ux + (mz - pmz) * uz);        // 내가 상대 쪽으로 이동한 속도
                double opV = clampV(-((ox - pox) * ux + (oz - poz) * uz));     // 상대가 내 쪽으로 이동한 속도
                myAdv += (myV - myAdv) * 0.4;
                opAdv += (opV - opAdv) * 0.4;
            }
        }
        pmx = mx; pmz = mz; pox = ox; poz = oz; have = true;
        pressure = Math.tanh((myAdv - opAdv) / 0.15);
    }
}
