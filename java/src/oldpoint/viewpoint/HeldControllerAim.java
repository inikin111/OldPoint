package oldpoint.viewpoint;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;
import zombie.characters.component.CharacterInputComponent;

/** Keep the native aiming input held independently of the virtual cursor's stick velocity. */
public final class HeldControllerAim {
    private HeldControllerAim() {}

    public static boolean resolve(Object source, boolean original) {
        if (original || !CameraController.topDownActive()) {
            return original;
        }
        IsoPlayer player = IsoPlayer.players[0];
        if (!GamepadAim.bound(player) || player.isDead() || player.getVehicle() != null
                || player.getCharacterInputComponent() != source) {
            return original;
        }
        CharacterInputComponent input = (CharacterInputComponent) source;
        if (!input.isJoypadButtonsActive() || input.isJoypadIgnoreAim()
                || input.isJoypadIgnoreAimUntilCentered() || input.isIgnoringAimingInput()
                || ControllerCameraControl.active() || viewpoint.platform.SettingsWindow.shown()
                || zombie.GameTime.isGamePaused()) {
            return original;
        }
        // Use the same native mapped action as cursor reach. In the Original preset
        // precision aim is the stick itself, so merely preserving the cursor is insufficient:
        // vanilla drops isAnyAimKeyDown as soon as that stick centres.
        return GamepadAim.distanceAimHeld(player);
    }

    @Patch(className = "zombie.characters.component.CharacterInputComponent",
            methodName = "isAimKeyDownInternal", strictMatch = true)
    public static final class InputPatch {
        @Patch.OnExit
        public static void exit(@Patch.This Object input, @Patch.Return(readOnly = false) boolean result) {
            result = HeldControllerAim.resolve(input, result);
        }
    }
}
