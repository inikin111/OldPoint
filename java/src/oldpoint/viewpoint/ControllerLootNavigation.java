package oldpoint.viewpoint;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import me.zed_0xff.zombie_buddy.Patch;
import viewpoint.platform.PadBind;
import viewpoint.platform.PadBinds;
import viewpoint.platform.PadChord;
import viewpoint.platform.PadInput;
import zombie.characters.IsoPlayer;
import zombie.inventory.ItemContainer;

public final class ControllerLootNavigation {
    private static final int UP = 13, DOWN = 14;
    private static final boolean[] buttons = new boolean[PadChord.COUNT];
    private static final boolean[] actionButtons = new boolean[PadChord.COUNT];
    private static int owner = -1, direction;
    private static boolean triggerDown, captured, failed;
    private static long started, repeatAt;
    private static Access access;
    static boolean playerColumn;
    private static int heldPanelButtons;
    private static int triggerCaptureOwner = -1, heldMenuTriggers;
    private static final int A = 0, X = 2, LEFT = 11, RIGHT = 12;

    private static void backpackCommand(String action, Object item, Object target) {
        Object fn = zombie.Lua.LuaManager.env.rawget("OldPointBackpackInput");
        if (fn != null) {
            zombie.Lua.LuaManager.caller.protectedCallVoid(zombie.Lua.LuaManager.thread, fn, action, item, target);
        }
    }


    private ControllerLootNavigation() {}

    private static Field field(Class<?> cls, String name) throws ReflectiveOperationException {
        Field field = cls.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class Access {
        final Class<?> model = Class.forName("viewpoint.interact.LootRows");
        final Class<?> row = Class.forName("viewpoint.interact.LootRows$Row");
        final Object menu = field(Class.forName("viewpoint.interact.LootMenu"), "rows").get(null);
        final Field rows = field(model, "rows"), selected = field(model, "selected"), chosen = field(model, "chosen");
        final Field container = field(row, "container"), heading = field(row, "heading"), items = field(row, "items");
        final Field locked = field(row, "locked"), inBag = field(row, "inBag");
        final Method move = model.getDeclaredMethod("move", int.class);
        ItemContainer lastWorldContainer;

        Access() throws ReflectiveOperationException {
            move.setAccessible(true);
        }

        boolean usable(Object r) throws IllegalAccessException {
            return container.get(r) != null && !locked.getBoolean(r);
        }

        ItemContainer selectedContainer() throws IllegalAccessException {
            List<?> list = (List<?>) rows.get(menu);
            int index = ControllerItemMenu.worldSelection(menu, selected.getInt(menu));
            if (index >= list.size()) {
                return null;
            }
            for (int i = index; i >= 0; i--) {
                Object r = list.get(i);
                if (heading.get(r) != null) {
                    return usable(r) ? (ItemContainer) container.get(r) : null;
                }
            }
            return null;
        }

        int firstItem(List<?> list, int header) throws IllegalAccessException {
            for (int i = header + 1; i < list.size() && heading.get(list.get(i)) == null; i++) {
                if (!((List<?>) items.get(list.get(i))).isEmpty()) {
                    return i;
                }
            }
            return header;
        }

        void focusContainer() throws IllegalAccessException {
            List<?> list = (List<?>) rows.get(menu);
            ItemContainer current = selectedContainer();
            ItemContainer preferred = current == null ? lastWorldContainer : current;
            int header = -1;
            for (int i = 0; i < list.size(); i++) {
                Object r = list.get(i);
                if (usable(r)) {
                    if (header < 0) {
                        header = i;
                    }
                    if (container.get(r) == preferred) {
                        header = i;
                        break;
                    }
                }
            }
            if (header >= 0) {
                selected.setInt(menu, firstItem(list, header));
                chosen.setBoolean(menu, true);
                lastWorldContainer = (ItemContainer) container.get(list.get(header));
            }
        }

        boolean cycle() throws IllegalAccessException {
            List<?> list = (List<?>) rows.get(menu);
            int current = selected.getInt(menu), first = -1, next = -1, count = 0, group = -1;
            for (int i = 0; i < list.size(); i++) {
                Object r = list.get(i);
                if (!usable(r)) {
                    continue;
                }
                group = i;
                int entry = firstItem(list, i);
                count++;
                if (first < 0) {
                    first = entry;
                }
                if (next < 0 && group > current) {
                    next = entry;
                }
            }
            if (count < 2) {
                return false;
            }
            selected.setInt(menu, next >= 0 ? next : first);
            chosen.setBoolean(menu, true);
            lastWorldContainer = selectedContainer();
            return true;
        }
    }

    static boolean hasWorldContainer() {
        if (!failed) {
            try {
                Access a = access();
                for (Object row : (List<?>) a.rows.get(a.menu)) {
                    if (a.usable(row)) {
                        return true;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                failure(error);
            }
        }
        return false;
    }

    static ItemContainer worldContainer() {
        if (!failed && Bridge.controllerItemMenuShown()) {
            try {
                return access().selectedContainer();
            } catch (ReflectiveOperationException | RuntimeException error) {
                failure(error);
            }
        }
        return null;
    }

    private static TitleText title;
    private static boolean titleFailed;

    private static final class TitleText {
        final Class<?> style = Class.forName("viewpoint.interact.MenuStyle");
        final Field font = field(style, "font"), zoom = field(style, "zoom"), line = field(style, "line");
        final Field look = field(style, "LOOK");
        final Method scale = look.getType().getDeclaredMethod("smallCaps");
        final Method label = Class.forName("viewpoint.interact.PanelRows").getDeclaredMethod("label",
                zombie.ui.TextManager.class, access().row);

        TitleText() throws ReflectiveOperationException {
            label.setAccessible(true);
            scale.setAccessible(true);
        }
    }

    public static boolean drawSelectedTitle(zombie.ui.TextManager text, Object row, int x, int y, float alpha) {
        if (titleFailed || !ControllerItemMenu.drawingControllerMenu()) {
            return false;
        }
        try {
            if (!ControllerItemMenu.selectedTitle(access().container.get(row))) {
                return false;
            }
            if (title == null) {
                title = new TitleText();
            }
            float scale = (float) title.scale.invoke(title.look.get(null));
            int baseline = y + Math.round(title.line.getInt(null) * 0.8f * (1 - scale));
            text.DrawString((zombie.ui.UIFont) title.font.get(null), x, baseline, title.zoom.getFloat(null) * scale,
                    (String) title.label.invoke(null, text, row), 1.0, 0.78, 0.24, alpha);
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            titleFailed = true;
            System.out.println("[OldPoint] selected container title unavailable: " + error);
            return false;
        }
    }

    @Patch(className = "viewpoint.interact.PanelRows", methodName = "head", strictMatch = true)
    public static final class SelectedHeading {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter(@Patch.Argument(0) zombie.ui.TextManager text, @Patch.Argument(1) Object row,
                @Patch.Argument(2) int x, @Patch.Argument(3) int y, @Patch.Argument(5) float alpha) {
            return ControllerLootNavigation.drawSelectedTitle(text, row, x, y, alpha);
        }
    }

    private static boolean panelPress(int id, int button, boolean dispatch) {
        IsoPlayer player = IsoPlayer.players[0];
        if (player == null || id != player.getJoypadBind() || button < 0 || button >= PadChord.COUNT) {
            return false;
        }
        int bit = 1 << button;
        if ((heldPanelButtons & bit) != 0) {
            return true;
        }
        if (failed || !Bridge.backpackMenuShown() || !eligible(player)) {
            return false;
        }
        if (button != LEFT && button != RIGHT && button != PadChord.LT && button != A && !(button == X && playerColumn)) {
            return false;
        }
        if (nativeItemAction(id, button, player)) {
            return false;
        }
        try {
            Object item = null, target = null;
            if (button == A || button == X) {
                Access a = access();
                List<?> rows = (List<?>) a.rows.get(a.menu);
                int index = a.selected.getInt(a.menu);
                if (index >= 0 && index < rows.size()) {
                    List<?> stack = (List<?>) a.items.get(rows.get(index));
                    target = a.selectedContainer();
                    if (!stack.isEmpty()) {
                        item = stack.get(0);
                    }
                }
                if (!playerColumn && item == null) {
                    return false; // VP owns A for context actions and expandable headings.
                }
            }
            if (dispatch) {
                heldPanelButtons |= bit;
                if (button == LEFT || button == RIGHT) {
                    boolean toPlayer = button == LEFT;
                    if (playerColumn != toPlayer) {
                        Access a = access();
                        if (!toPlayer || a.selectedContainer() == null) {
                            a.focusContainer();
                        }
                        if (toPlayer) {
                            BackpackPanel.focusFirst();
                        }
                        playerColumn = toPlayer;
                    }
                    direction = 0;
                } else if (button == PadChord.LT) {
                    backpackCommand("cycle", null, null);
                } else {
                    String operation = button == X ? "putAll" : playerColumn ? "put" : "take";
                    backpackCommand(operation, item, target);
                }
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failure(error);
            return false;
        }
    }

    public static boolean blocksGameInput(int id, int button) {
        if (button == PadChord.LT || button == PadChord.RT) {
            return menuTrigger(id, button);
        }
        return panelPress(id, button, false);
    }

    // VP samples the physical axes directly. Game-side reads only test ownership.
    public static boolean menuTrigger(int id, int button) {
        IsoPlayer p = IsoPlayer.players[0];
        if (id < 0 || p == null || id != p.getJoypadBind()) return false;
        if (id != triggerCaptureOwner) {
            triggerCaptureOwner = id;
            heldMenuTriggers = 0;
        }
        int mask = 1 << button;
        if (eligible(p) && (button == PadChord.RT || Bridge.backpackMenuShown())) {
            heldMenuTriggers |= mask;
        }
        return (heldMenuTriggers & mask) != 0;
    }

    private static boolean eligible(IsoPlayer p) {
        return p != null && p.isJoypadButtonsActive() && PadInput.capturing() == null && Bridge.controllerItemMenuShown();
    }

    private static boolean nativeItemAction(int id, int button, IsoPlayer player) {
        PadChord use = PadBinds.LOOT_USE.chord(), place = PadBinds.LOOT_PLACE.chord();
        if ((use == null || use.button() != button) && (place == null || place.button() != button)) {
            return false;
        }
        PadInput.sample(id, actionButtons);
        actionButtons[button] = true;
        PadBind binding = PadInput.firing(button, actionButtons, player.isAiming(), PadBinds.loot());
        return binding == PadBinds.LOOT_USE || binding == PadBinds.LOOT_PLACE;
    }

    private static Access access() throws ReflectiveOperationException {
        if (access == null) {
            access = new Access();
        }
        return access;
    }

    private static void failure(Exception e) {
        failed = true;
        System.out.println("[OldPoint] controller loot navigation unavailable: " + e);
    }

    public static boolean trigger(int id, boolean down) {
        IsoPlayer p = IsoPlayer.players[0];
        if (p == null || id < 0 || id != p.getJoypadBind()) {
            return false;
        }
        if (owner != id) {
            owner = id;
            triggerDown = false;
            captured = false;
            direction = 0;
        }
        if (!down) {
            triggerDown = false;
            captured = false;
        } else if (!triggerDown) {
            triggerDown = true;
            if (!failed && eligible(p) && !nativeItemAction(id, PadChord.RT, p)) {
                try {
                    captured = access().cycle();
                } catch (ReflectiveOperationException | RuntimeException error) {
                    failure(error);
                }
            }
        }
        return captured;
    }

    private static final int[] PANEL_BUTTONS = {LEFT, RIGHT, PadChord.LT, A, X};

    private static boolean plain(PadBind bind, int button) {
        PadChord chord = bind.chord();
        return chord != null && chord.button() == button && chord.held().isEmpty() && !chord.aiming();
    }

    public static boolean ownsScroll(PadBind bind) {
        return !failed && eligible(IsoPlayer.players[0]) && (bind == PadBinds.LOOT_UP && plain(bind, UP)
                || bind == PadBinds.LOOT_DOWN && plain(bind, DOWN));
    }

    public static boolean ownsTriggerPress(int id, int button) {
        return panelPress(id, button, true) || button == PadChord.RT && trigger(id, true);
    }

    @Patch(className = "viewpoint.interact.LootPad", methodName = "press", strictMatch = true)
    public static final class MenuPressPatch {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter(@Patch.Argument(0) int id, @Patch.Argument(1) int button) {
            return ControllerLootNavigation.ownsTriggerPress(id, button);
        }

        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int id, @Patch.Argument(1) int button,
                @Patch.Return(readOnly = false) boolean result) {
            if (ControllerLootNavigation.ownsTriggerPress(id, button)) {
                result = true;
            }
        }
    }

    public static void poll() {
        IsoPlayer p = IsoPlayer.players[0];
        if (!GamepadAim.bound(p) || p.getJoypadBind() < 0) {
            heldPanelButtons = 0;
            heldMenuTriggers = 0;
            playerColumn = false;
            owner = -1;
            direction = 0;
            return;
        }
        int id = p.getJoypadBind();
        // Read the same raw button states that VP uses before its repeat/debounce handling.
        PadInput.sample(id, buttons);
        if (owner != id) {
            heldPanelButtons = 0;
            playerColumn = false;
        }
        trigger(id, buttons[PadChord.RT]);
        if (!Bridge.backpackMenuShown()) {
            playerColumn = false;
            if (access != null) {
                access.lastWorldContainer = null;
            }
        }
        for (int b = 0; b < buttons.length; b++) {
            if (!buttons[b]) {
                heldPanelButtons &= ~(1 << b);
                heldMenuTriggers &= ~(1 << b);
            }
        }
        if (Bridge.backpackMenuShown()) {
            for (int b : PANEL_BUTTONS) {
                if (buttons[b]) {
                    panelPress(id, b, true);
                }
            }
        }
        int step = 0;
        if (!failed && eligible(p)) {
            if (buttons[UP] && plain(PadBinds.LOOT_UP, UP) && !nativeItemAction(id, UP, p)) {
                step--;
            }
            if (buttons[DOWN] && plain(PadBinds.LOOT_DOWN, DOWN) && !nativeItemAction(id, DOWN, p)) {
                step++;
            }
        }
        long now = System.nanoTime();
        boolean fresh = step != direction;
        direction = step;
        if (step == 0 || !fresh && now < repeatAt) {
            return;
        }
        try {
            Access a = access();
            if (playerColumn) {
                BackpackPanel.move(step);
            } else {
                ItemContainer before = a.selectedContainer();
                if (before != null) {
                    a.lastWorldContainer = before;
                }
                a.move.invoke(a.menu, step);
            }
            if (fresh) {
                started = now;
            }
            long interval = now - started >= 450_000_000L ? 45_000_000L : 85_000_000L;
            repeatAt = now + (fresh ? 160_000_000L : interval);
        } catch (ReflectiveOperationException | RuntimeException error) {
            failure(error);
        }
    }

    @Patch(className = "viewpoint.interact.LootPad", methodName = "frame", strictMatch = true)
    public static final class SamplePatch {
        @Patch.OnExit
        public static void exit() {
            ControllerLootNavigation.poll();
        }
    }

    @Patch(className = "viewpoint.interact.LootMenu", methodName = "padAsk", strictMatch = true)
    public static final class ScrollPatch {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter(@Patch.Argument(0) PadBind bind) {
            return ControllerLootNavigation.ownsScroll(bind);
        }
    }

    @Patch(className = "zombie.input.JoypadManager", methodName = "getLTValue", strictMatch = true)
    public static final class LeftTriggerPatch {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int id, @Patch.Return(readOnly = false) float value) {
            if (value > -0.8f && ControllerLootNavigation.blocksGameInput(id, PadChord.LT)) {
                value = -1.0f;
            }
        }
    }

    @Patch(className = "zombie.input.JoypadManager", methodName = "getRTValue", strictMatch = true)
    public static final class TriggerPatch {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int id, @Patch.Return(readOnly = false) float value) {
            if (value > -0.8f && ControllerLootNavigation.menuTrigger(id, PadChord.RT)) {
                value = -1.0f;
            }
        }
    }

    @Patch(className = "zombie.input.JoypadManager", methodName = "isLTPressed", strictMatch = true)
    public static final class LeftPressed {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int id, @Patch.Return(readOnly = false) boolean down) {
            if (down && ControllerLootNavigation.menuTrigger(id, PadChord.LT)) down = false;
        }
    }

    @Patch(className = "zombie.input.JoypadManager", methodName = "isRTPressed", strictMatch = true)
    public static final class RightPressed {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int id, @Patch.Return(readOnly = false) boolean down) {
            if (down && ControllerLootNavigation.menuTrigger(id, PadChord.RT)) down = false;
        }
    }

    @Patch(className = "viewpoint.interact.LootPad", methodName = "gameSees", strictMatch = true)
    public static final class GameInputPatch {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) zombie.characters.CharacterJoypadButtonBinding binding,
                @Patch.Argument(1) int id, @Patch.Return(readOnly = false) boolean result) {
            if (result && ControllerLootNavigation.blocksGameInput(id, viewpoint.input.PadVanilla.input(binding))) {
                result = false;
            }
        }
    }
}
