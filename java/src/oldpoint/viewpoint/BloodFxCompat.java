package oldpoint.viewpoint;

import me.zed_0xff.zombie_buddy.Patch;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import zombie.characters.IsoPlayer;

/** Blood FX 1.6.1 derives its hit-region ray from the view matrix, independently of Viewpoint's add-on aim API. */
public final class BloodFxCompat {
    private static volatile boolean requested;
    private static volatile Sample latest;
    private static final Vector3f origin = new Vector3f();
    private static final Vector3f direction = new Vector3f();
    private static final Vector3f ground = new Vector3f();
    private static final ThreadLocal<Matrix4f> basis = ThreadLocal.withInitial(Matrix4f::new);

    public record Sample(float x, float height, float y, float dx, float dh, float dy, long sampledAt) {}

    private BloodFxCompat() {}

    /** Resolve controller input and projection together on the game thread. */
    static void sample() {
        if (!requested) {
            return;
        }
        IsoPlayer player = IsoPlayer.getInstance();
        if (!CameraController.topDownActive() || player == null || !Pointer.hasProjection()
                || !Pointer.ballisticsRay(player.getZ(), origin, direction, ground)) {
            latest = null;
            return;
        }
        latest = new Sample(origin.x, origin.y, origin.z, direction.x, direction.y, direction.z, System.nanoTime());
    }

    public static Sample current() {
        requested = true;
        Sample sample = latest;
        return sample != null && Bridge.drawTopDown() && System.nanoTime() - sample.sampledAt() < 500_000_000L
                ? sample : null;
    }

    public static Matrix4f directionMatrix(Sample ray) {
        // Aim.capture reads only row 2. World X and Y increase opposite render X and Z.
        return basis.get().m02(ray.dx()).m12(-ray.dh()).m22(ray.dy());
    }

    @Patch(className = "bloodfx.Aim", methodName = "capture", strictMatch = false)
    public static final class CapturePatch {
        @Patch.OnEnter
        public static void enter(
                @Patch.Argument(value = 0, readOnly = false) Matrix4f view,
                @Patch.Argument(value = 1, readOnly = false) float eyeX,
                @Patch.Argument(value = 2, readOnly = false) float eyeUp,
                @Patch.Argument(value = 3, readOnly = false) float eyeZ,
                @Patch.Argument(4) double originX,
                @Patch.Argument(5) double originUp,
                @Patch.Argument(6) double originZ) {
            Sample ray = BloodFxCompat.current();
            if (ray != null) {
                view = BloodFxCompat.directionMatrix(ray);
                eyeX = (float) (-ray.x() - originX);
                eyeUp = (float) (ray.height() - originUp);
                eyeZ = (float) (-ray.y() - originZ);
            }
        }
    }
}
