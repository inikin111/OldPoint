package oldpoint.viewpoint;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;
import zombie.inventory.types.HandWeapon;
import zombie.core.Core;
import zombie.core.textures.Texture;
import zombie.input.Mouse;
import zombie.iso.Vector2;

/** Keep the native melee cursor proportional to the overhead scene. */
public final class CursorScale {
    private static final class Draw {
        int index = -1;
        boolean sizing, melee, gamepad;
        int width, height;
    }

    private static final ThreadLocal<Draw> drawing = ThreadLocal.withInitial(Draw::new);
    private static Texture cursorTexture;

    private CursorScale() {}

    public static void begin(int index) {
        Draw draw = drawing.get();
        draw.index = -1;
        if (!CameraController.topDownActive()) {
            return;
        }
        IsoPlayer player = IsoPlayer.getInstance();
        if (player == null || !player.isLocalPlayer() || IsoPlayer.getPlayerIndex(player) != index) {
            return;
        }
        draw.index = index;
        draw.melee = !(player.getPrimaryHandItem() instanceof HandWeapon weapon && weapon.isRanged());
        draw.gamepad = GamepadAim.bound(player);
        draw.sizing = true;
        draw.width = draw.height = 0;
    }

    public static void end() {
        drawing.get().index = -1;
    }

    /** Visible ring centre in the native 128x256 isocursor asset, not its mouse hotspot. */
    private static boolean textureReady() {
        if (cursorTexture == null) {
            cursorTexture = Texture.getSharedTexture("media/ui/isocursor.png");
        }
        return cursorTexture != null && cursorTexture.isReady();
    }

    public static boolean ring(Vector2 result) {
        if (!textureReady()) {
            return false;
        }
        float zoom = Layout.CAMERA_ZOOM_SCALE * Zoom.renderedFactor();
        if (!Float.isFinite(zoom) || zoom <= 0) {
            return false;
        }
        // Match IsoCursor.render's size truncation and integer half-size exactly.
        int width = (int) (cursorTexture.getWidth() * Core.tileScale / 2f / zoom);
        int height = (int) (cursorTexture.getHeight() * Core.tileScale / 2f / zoom);
        result.set(
                Mouse.getXA() + ringOffset(width, true),
                Mouse.getYA() + ringOffset(height, false));
        return true;
    }

    static float ringOffset(int size, boolean horizontal) {
        return size * (horizontal ? 65.5f / 128f : 229f / 256f) - size / 2;
    }

    static float nativeRingOffset(int index, boolean horizontal) {
        Draw draw = drawing.get();
        if (draw.index != index || !draw.gamepad) {
            return 0;
        }
        return ringOffset(horizontal ? draw.width : draw.height, horizontal);
    }

    public static float sizingZoom(int index, float original) {
        Draw draw = drawing.get();
        if (draw.index != index || !draw.sizing) {
            return original;
        }
        // IsoCursor.render's first getZoom call calculates the cursor's dimensions.
        // Consume it once: screen coordinates, FBO sampling and other UI retain
        // their real game zoom. Native code centers and clips the resized texture.
        draw.sizing = false;
        float zoom = draw.melee ? Layout.CAMERA_ZOOM_SCALE * Zoom.renderedFactor() : original;
        if (draw.gamepad && zoom > 0 && textureReady()) {
            float factor = 1f / zoom;
            draw.width = (int) (cursorTexture.getWidth() * Core.tileScale / 2f * factor);
            draw.height = (int) (cursorTexture.getHeight() * Core.tileScale / 2f * factor);
        }
        return zoom;
    }

    @Patch(className = "zombie.iso.sprite.IsoCursor", methodName = "render", strictMatch = true)
    public static final class RenderPatch {
        @Patch.OnEnter
        public static void enter(@Patch.Argument(0) int player) {
            CursorScale.begin(player);
        }

        @Patch.OnExit(onThrowable = Throwable.class)
        public static void exit() {
            CursorScale.end();
        }
    }

    @Patch(className = "zombie.core.Core", methodName = "getZoom", strictMatch = true)
    public static final class SizingZoomPatch {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int player, @Patch.Return(readOnly = false) float result) {
            result = CursorScale.sizingZoom(player, result);
        }
    }
}
