package oldpoint.viewpoint;

import zombie.iso.Vector2;

public final class GamepadMotionTest {
    public static void main(String[] args) {
        for (double angle : new double[] {-14.99, 0, 14.99}) {
            double x = Math.sin(Math.toRadians(angle)), y = Math.cos(Math.toRadians(angle));
            sector(x, -y, 1);
            sector(x, y, 2);
        }
        for (double angle : new double[] {15.01, 45, 90, 135, 164.99}) {
            double x = Math.sin(Math.toRadians(angle)), y = Math.cos(Math.toRadians(angle));
            sector(x, y, 4);
            sector(-x, y, 3);
        }
        sector(0, 0, 0);
        sector(.1, .1, 0);
        sector(Double.NaN, 0, 0);
        for (float gain : new float[] {0.2f, 0.5f, 1f, 2f, 4f}) {
            for (int fps : new int[] {30, 60, 144}) {
                var motion = new GamepadCursorMotion();
                var out = new Vector2();
                long start = 1_000_000_000L;
                move(motion, 1, 0, gain, start, out);
                for (int tick = 1; tick <= fps; tick++) {
                    long now = start + Math.round(tick * 1e9 / fps);
                    move(motion, 1, 0, gain, now, out);
                    float previous = out.x;
                    move(motion, 1, 0, gain, now, out);
                    near(out.x, previous, "duplicate sample");
                }
                near(out.x, 100 + 300 * gain, "one second movement");
                move(motion, 0, 0, gain, start + 1_010_000_000L, out);
                near(out.x, 100 + 300 * gain, "release must retain position");
                move(motion, -1, 0, gain, start + 1_020_000_000L, out);
                near(out.x, 100 + 297 * gain, "reverse stick moves back from current position");
                for (int tick = 3; tick <= 120; tick++) {
                    move(motion, .05f, -.05f, gain, start + 1_000_000_000L + tick * 10_000_000L, out);
                }
                near(out.x, 100 + 297 * gain, "dead zone must hold indefinitely");
                near(out.y, 100, "axis drift");
                // Camera/player movement changes the proposed starting point, not an active cursor.
                motion.advance(0, 0, gain, start + 9_000_000_000L, 800, 900, 10000, 10000, out);
                near(out.x, 100 + 297 * gain, "pause or camera motion must not recenter");
                near(out.y, 100, "camera motion must not drag the cursor");
            }
        }
        var motion = new GamepadCursorMotion();
        var out = new Vector2();
        move(motion, 1, 1, 1, 1_000_000_000L, out);
        move(motion, 1, 1, 1, 1_100_000_000L, out);
        near((float) Math.hypot(out.x - 100, out.y - 100), 30, "diagonal speed");
        // Partial stick controls speed, not the cursor's distance from the player.
        float previous = out.x;
        move(motion, .575f, 0, 1, 1_200_000_000L, out);
        near(out.x, previous + 15, "half-speed stick must move outward without snapping inward");
        motion.reset();
        move(motion, 1, 1, 1, 2_000_000_000L, out);
        near(out.x, 100, "new aiming session starts at supplied position");
        float[] candidates = {17, 1, 2, 3, 0, 23, 4, 5, 6, 0};
        if (BallisticsAim.restrictCameraHits(23, candidates, 2) != 1 || candidates[0] != 23 || candidates[1] != 4
                || BallisticsAim.restrictCameraHits(17, candidates, 1) != 0) {
            throw new AssertionError("Switching targets must discard hits from the previous zombie");
        }
        Bridge.configureGamepadAim(0.2, false);
        Bridge.setLockSensitivity(4);
        near(GamepadAim.gain, 0.2f, "aim multiplier");
        near(GamepadAim.lockGain, 4, "independent lock multiplier");
        Bridge.configureGamepadAim(1, false);
        Bridge.setLockSensitivity(1);
        System.out.println("PASS: free cursor, no rebound, 300px/s base, frame-rate independence and duplicate reads");
    }

    private static void move(GamepadCursorMotion motion, float x, float y, float gain, long time, Vector2 out) {
        motion.advance(x, y, gain, time, 100, 100, 10000, 10000, out);
    }

    private static void sector(double x, double y, int expected) {
        if (ControllerCameraControl.sector(x, y) != expected) {
            throw new AssertionError("L3 camera sector at " + x + "," + y);
        }
    }

    private static void near(float actual, float expected, String message) {
        if (Math.abs(actual - expected) > 0.02) {
            throw new AssertionError(message + ": " + actual + " expected " + expected);
        }
    }
}
