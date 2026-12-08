package oldpoint.viewpoint;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.CharacterJoypadButtonBinding;
import zombie.input.JoypadButton;
import zombie.characters.IsoPlayer;
import zombie.GameTime;
import viewpoint.platform.SettingsWindow;

/** Input reserved by the held-L3 Lua panel; never affects another camera/input mode. */
public final class ControllerCameraControl {
    static volatile boolean useLB = true;
    private static volatile boolean shown;

    public static boolean reservesLB(int id) {
        IsoPlayer p = IsoPlayer.players[0];
        return useLB && CameraController.topDownActive() && GamepadAim.bound(p)
                && p.getJoypadBind() == id && !p.isDead() && p.getVehicle() == null;
    }

    @Patch(className = "zombie.characters.CharacterJoypadButtonBinding", methodName = "isDown", strictMatch = true)
    public static final class ShoulderAction {
        @Patch.OnExit
        public static void exit(@Patch.This CharacterJoypadButtonBinding action, @Patch.Argument(0) int id,
                                @Patch.Return(readOnly = false) boolean down) {
            if (down && (action == CharacterJoypadButtonBinding.RackFirearm || action == CharacterJoypadButtonBinding.ManualFloorAtk)
                    && action.containsBinding(JoypadButton.LeftBump) && JoypadButton.LeftBump.isDown(id)
                    && ControllerCameraControl.reservesLB(id)) down = false;
        }
    }
    private static long sampled, nextStep;
    private static int previousSector;
    private static final double VERTICAL_CONE = Math.tan(Math.toRadians(15));

    private ControllerCameraControl() {}

    public static boolean active() {
        IsoPlayer player = IsoPlayer.players[0];
        return shown && CameraController.topDownActive() && GamepadAim.bound(player)
                && !player.isDead() && player.getVehicle() == null;
    }

    public static void show(boolean value) {
        shown = value;
        sampled = nextStep = 0;
        previousSector = 0;
    }

    /** 0: dead zone, 1/2: zoom in/out, 3/4: orbit left/right. */
    static int sector(double x, double y) {
        double length = Math.hypot(x, y);
        if (!Double.isFinite(length) || length <= 0.2) {
            return 0;
        }
        if (Math.abs(x) <= Math.abs(y) * VERTICAL_CONE) {
            return y < 0 ? 1 : 2;
        }
        return x < 0 ? 3 : 4;
    }

    public static int update(double x, double y) {
        if (!active() || GameTime.isGamePaused() || SettingsWindow.shown()) {
            sampled = nextStep = 0;
            previousSector = 0;
            return 0;
        }
        long now = System.nanoTime();
        double seconds = sampled == 0 ? 0 : Math.max(0, Math.min(0.1, (now - sampled) * 1e-9));
        sampled = now;
        int selected = sector(x, y);
        double strength = Math.min(1, Math.max(0, (Math.hypot(x, y) - 0.2) / 0.8));
        if (selected == 1 || selected == 2) {
            boolean step = selected != previousSector || now >= nextStep;
            if (step) {
                nextStep = now + 300_000_000L;
            }
            Zoom.controllerAdjust(selected == 1 ? -1 : 1, seconds * strength, step);
        } else if (selected == 3 || selected == 4) {
            CameraController.controllerOrbit((selected == 3 ? -1 : 1) * strength, seconds);
        }
        previousSector = selected;
        return selected;
    }
}
