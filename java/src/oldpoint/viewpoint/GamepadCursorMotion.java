package oldpoint.viewpoint;

import zombie.iso.Vector2;

/** Virtual mouse: stick deflection controls velocity, never an absolute aim radius. */
final class GamepadCursorMotion {
    static final float PIXELS_PER_SECOND = 300f;
    private float x, y;
    private long sampled;
    private boolean active;

    void reset() {
        active = false;
        x = y = 0;
    }

    void constrainTo(Vector2 cursor) {
        x = cursor.x;
        y = cursor.y;
    }

    void advance(float stickX, float stickY, float gain, long now, float startX, float startY,
                 int width, int height, Vector2 out) {
        if (!active) {
            x = startX;
            y = startY;
            active = true;
            sampled = now;
        }
        // A pause stalls movement without discarding the cursor's position.
        long elapsed = now - sampled;
        double dt = elapsed < 0 || elapsed > 250_000_000L ? 0 : Math.min(0.1, elapsed / 1e9);
        sampled = now;
        double length = Math.hypot(stickX, stickY);
        if (Double.isFinite(length) && length > 0.15) {
            double travel = Math.min(1, (length - 0.15) / 0.85);
            double step = PIXELS_PER_SECOND * gain * travel * dt / length;
            x += stickX * step;
            y += stickY * step;
        }
        float margin = Math.min(32f, Math.min(width, height) * 0.05f);
        x = Math.max(margin, Math.min(width - margin, x));
        y = Math.max(margin, Math.min(height - margin, y));
        out.set(x, y);
    }
}
