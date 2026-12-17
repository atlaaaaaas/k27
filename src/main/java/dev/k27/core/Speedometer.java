package dev.k27.core;

/**
 * 속도/가속도 계산 (순수 계산, 마인크래프트 타입 없음).
 * 매 틱 좌표를 넣으면 직전 틱과의 차이로 속도(블록/초)를 구한다.
 *  - relative : 시선 방향으로 투영한 속도. 앞으로 가면 +, 뒤로 가면 -, 정면에서 벗어난 이동은 작게 나온다.
 *               (vertical 이 켜져 있으면 pitch 까지 반영한 3D 시선 방향)
 *  - 그 외    : 방향과 무관한 실제 속력(항상 0 이상)
 */
public final class Speedometer {
    private Speedometer() {}

    /** 블록/초 (relative 이면 부호 있음) */
    public static double speed;
    /** 블록/초^2 : 속도 변화율(부드럽게 평활) */
    public static double accel;
    /** 마지막으로 눈에 띄게 움직인 시각 (자동 숨김용) */
    public static long lastMoveNanos = 0;

    private static double px, py, pz, prevSpeed;
    private static boolean have;

    public static void reset() {
        speed = accel = prevSpeed = 0;
        have = false;
    }

    public static void step(double x, double y, double z, float yawDeg, float pitchDeg, boolean relative, boolean vertical) {
        if (!have) { px = x; py = y; pz = z; have = true; speed = 0; return; }
        double dx = x - px, dy = y - py, dz = z - pz;
        px = x; py = y; pz = z;
        // 한 틱에 10블록 이상 움직였으면 순간이동으로 보고 무시
        if (dx * dx + dy * dy + dz * dz > 100) { speed = 0; prevSpeed = 0; return; }
        if (!vertical) dy = 0;

        double v;
        if (relative) {
            double yaw = Math.toRadians(yawDeg);
            double fx = -Math.sin(yaw), fz = Math.cos(yaw), fy = 0;
            if (vertical) {
                double pitch = Math.toRadians(pitchDeg), cp = Math.cos(pitch);
                fx *= cp; fz *= cp; fy = -Math.sin(pitch);
            }
            v = (dx * fx + dy * fy + dz * fz) * 20.0;
        } else {
            v = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
        }
        speed = v;
        accel += ((v - prevSpeed) * 20.0 - accel) * 0.3;
        prevSpeed = v;
        if (Math.abs(v) > 0.3) lastMoveNanos = System.nanoTime();
    }
}
