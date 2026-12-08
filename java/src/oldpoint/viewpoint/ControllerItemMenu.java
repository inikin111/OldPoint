package oldpoint.viewpoint;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;

/** Controller-only adapter; native VP still collects reachable targets and draws/operates its menu. */
public final class ControllerItemMenu {
    private static final ThreadLocal<Boolean> drawing = new ThreadLocal<>();
    private static Object offsetX, offsetY;
    private static boolean failed;
    private static StyleAccess style;
    private static Object unfocusedRows;
    private static int savedSelection;
    private static zombie.inventory.ItemContainer renderContainer;
    private static final ThreadLocal<float[]> savedStyle = new ThreadLocal<>();
    private static final ThreadLocal<Integer> menuHeight = new ThreadLocal<>();

    private ControllerItemMenu() {}

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field result = type.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static Method method(Class<?> type, String name, Class<?>... args) throws ReflectiveOperationException {
        Method result = type.getDeclaredMethod(name, args);
        result.setAccessible(true);
        return result;
    }

    private static final class StyleAccess {
        final Class<?> type = Class.forName("viewpoint.interact.MenuStyle");
        final Field line = field(type, "line"), zoom = field(type, "zoom"), unit = field(type, "unit");
        final Class<?> panel = Class.forName("viewpoint.interact.LootPanel");
        final Class<?> rowsType = Class.forName("viewpoint.interact.LootRows");
        final Field menuRows = field(Class.forName("viewpoint.interact.LootMenu"), "rows");
        final Field rows = field(rowsType, "rows"), selected = field(rowsType, "selected");
        final Method loot = method(Class.forName("viewpoint.interact.LootMenu"), "loot");
        final Method shown = method(panel, "shown", boolean.class);
        final Method pinned = method(panel, "pinned", rowsType, int.class);
        final Method before = method(panel, "before", rowsType, int.class, int.class);
        final Method height = method(Class.forName("viewpoint.interact.PanelRows"), "height",
                Class.forName("viewpoint.interact.LootRows$Row"));
        final Field keys = field(Class.forName("viewpoint.interact.LootKeys"), "entries");
        final Method band = method(panel, "bandHeight", List.class);
        final Method px = method(type, "px", int.class);

        StyleAccess() throws ReflectiveOperationException {}

        int measure() throws ReflectiveOperationException {
            Object all = menuRows.get(null);
            List<?> list = (List<?>) rows.get(all);
            int count = (int) shown.invoke(null, loot.invoke(null));
            int start = Math.max(0, Math.min(selected.getInt(all) - count / 2, list.size() - count));
            int pin = (int) pinned.invoke(null, all, start);
            int total = (int) px.invoke(null, 4) * 2;
            if (pin >= 0) {
                total += (int) height.invoke(null, list.get(pin));
                start++;
                count--;
            }
            for (int i = start; i < list.size() && i - start < count; i++) {
                total += (int) before.invoke(null, all, i, i > start ? i - 1 : pin);
                total += (int) height.invoke(null, list.get(i));
            }
            return total + (int) band.invoke(null, keys.get(null));
        }
    }

    static void ray(IsoPlayer player, float[] out) {
        facingRay(player.getX(), player.getY(), player.getZ(),
                player.getForwardDirectionX(), player.getForwardDirectionY(), out);
    }

    static void facingRay(float x, float y, float floor, float dx, float dy, float[] out) {
        float horizontal = (float) Math.hypot(dx, dy);
        out[0] = x;
        out[1] = y;
        out[2] = floor * 2.4494896f + 1.0f;
        if (!Float.isFinite(horizontal) || horizontal < 0.0001f) {
            out[3] = out[4] = out[5] = 0;
            return;
        }
        // Look slightly down from the chest, independent of the mouse and orbit camera.
        float scale = (float) (1 / Math.sqrt(1 + 0.35 * 0.35));
        out[3] = dx / horizontal * scale;
        out[4] = dy / horizontal * scale;
        out[5] = -0.35f * scale;
    }

    public static void beginPanel() {
        renderContainer = null;
        BackpackPanel.begin();
        drawing.remove();
        menuHeight.remove();
        if (failed || !Bridge.controllerItemMenuActive()) {
            return;
        }
        try {
            if (offsetX == null) {
                Class<?> type = Class.forName("viewpoint.interact.LootPanel");
                Field x = type.getDeclaredField("OFFSET_X");
                Field y = type.getDeclaredField("OFFSET_Y");
                x.setAccessible(true);
                y.setAccessible(true);
                offsetX = x.get(null);
                offsetY = y.get(null);
            }
            if (style == null) {
                style = new StyleAccess();
            }
            drawing.set(Boolean.TRUE);
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            System.out.println("[OldPoint] controller loot panel positioning unavailable: " + error);
        }
    }

    public static void endPanel() {
        renderContainer = null;
        float[] previous = savedStyle.get();
        if (previous != null) {
            try {
                style.line.setInt(null, (int) previous[0]);
                style.zoom.setFloat(null, previous[1]);
                style.unit.setFloat(null, previous[2]);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException("Could not restore VP menu style", error);
            } finally {
                savedStyle.remove();
            }
        }
        menuHeight.remove();
        drawing.remove();
    }

    public static void enlarge() {
        if (drawing.get() == null || savedStyle.get() != null) {
            return;
        }
        try {
            int line = style.line.getInt(null);
            float zoom = style.zoom.getFloat(null), unit = style.unit.getFloat(null);
            savedStyle.set(new float[] {line, zoom, unit});
            style.line.setInt(null, Math.round(line * 1.5f));
            style.zoom.setFloat(null, zoom * 1.5f);
            style.unit.setFloat(null, unit * 1.5f);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Could not scale VP controller menu", error);
        }
    }

    public static float offset(Object setting, float original) {
        // Temporary return overrides only: never write or save the user's VP offset settings.
        return drawing.get() != null && (setting == offsetX || setting == offsetY) ? 1.0f : original;
    }

    public static int screenSize(int original, boolean horizontal) {
        if (drawing.get() == null) {
            return original;
        }
        if (horizontal) {
            return Math.max(1, original - 32);
        }
        try {
            Integer height = menuHeight.get();
            if (height == null) {
                height = style.measure();
                menuHeight.set(height);
            }
            realHeight = original;
            return layoutHeight(original, height);
        } catch (ReflectiveOperationException error) {
            return Math.max(1, original - 64);
        }
    }

    static int realHeight;

    public static int columnWidth(int original) {
        if (drawing.get() == null || !Bridge.backpackMenuShown()) return original;
        // Reserve the gutter for A and the outside margins on narrow displays.
        int available = zombie.core.Core.getInstance().getScreenWidth() - 80;
        return Math.max(1, Math.min(340, available / 2));
    }

    @Patch(className = "viewpoint.interact.LootPanel", methodName = "width", strictMatch = true)
    public static final class FixedColumnWidth {
        @Patch.OnExit
        public static void exit(@Patch.Return(readOnly = false) int width) {
            width = ControllerItemMenu.columnWidth(width);
        }
    }

    public static void panelBounds(int x, int y, int width) {
        BackpackPanel.bounds(x, y, width);
        if (drawing.get() != null && !BackpackPanel.drawingPlayerColumn()) {
            renderContainer = ControllerLootNavigation.worldContainer();
        }
        if (drawing.get() == null || unfocusedRows != null || !BackpackPanel.hideWorldKey()) {
            return;
        }
        try {
            // Scroll position and footer have already been calculated from the real selection.
            Object rows = style.menuRows.get(null);
            savedSelection = style.selected.getInt(rows);
            style.selected.setInt(rows, -1);
            unfocusedRows = rows;
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void restoreWorldSelection() {
        if (unfocusedRows != null) {
            try {
                style.selected.setInt(unfocusedRows, savedSelection);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            } finally {
                unfocusedRows = null;
            }
        }
    }

    static int worldSelection(Object model, int selection) {
        return model == unfocusedRows ? savedSelection : selection;
    }

    static boolean selectedTitle(Object container) {
        return drawing.get() != null && container != null
                && (BackpackPanel.isCurrentBag(container) || container == renderContainer);
    }

    static boolean drawingControllerMenu() {
        return drawing.get() != null;
    }

    @Patch(className = "viewpoint.interact.LootPanel", methodName = "panel", strictMatch = true)
    public static final class PanelBounds {
        @Patch.OnEnter
        public static void enter(@Patch.Argument(0) int x, @Patch.Argument(1) int y, @Patch.Argument(2) int width) {
            ControllerItemMenu.panelBounds(x, y, width);
        }
    }

    @Patch(className = "viewpoint.interact.LootKeys", methodName = "take", strictMatch = true)
    public static final class SharedKey {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter() {
            return BackpackPanel.hideWorldKey();
        }
    }

    @Patch(className = "viewpoint.interact.PanelRows", methodName = "lit", strictMatch = true)
    public static final class WorldRowHighlight {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter() {
            return BackpackPanel.hideWorldKey();
        }
    }

    static int layoutHeight(int screenHeight, int panelHeight) {
        // Match the prompt column's 74% top anchor; tall lists grow upwards to stay on screen.
        return Math.max(1, Math.min(screenHeight - 64, Math.round(screenHeight * 0.74f) + panelHeight));
    }

    @Patch(className = "viewpoint.interact.MenuStyle", methodName = "frame", strictMatch = true)
    public static final class ScalePatch {
        @Patch.OnExit
        public static void exit() {
            ControllerItemMenu.enlarge();
        }
    }

    @Patch(className = "viewpoint.interact.LootPanel", methodName = "render", strictMatch = true)
    public static final class PanelScope {
        @Patch.OnEnter
        public static void enter() {
            ControllerItemMenu.beginPanel();
        }

        @Patch.OnExit(onThrowable = Throwable.class)
        public static void exit() {
            try {
                ControllerItemMenu.restoreWorldSelection();
                BackpackPanel.draw();
            } finally {
                ControllerItemMenu.endPanel();
            }
        }
    }

    @Patch(className = "viewpoint.platform.LiveSettings$Number", methodName = "get", strictMatch = true)
    public static final class PanelOffset {
        @Patch.OnExit
        public static void exit(@Patch.This Object setting, @Patch.Return(readOnly = false) float result) {
            result = ControllerItemMenu.offset(setting, result);
        }
    }

    @Patch(className = "zombie.core.Core", methodName = "getScreenWidth", strictMatch = true)
    public static final class PanelWidth {
        @Patch.OnExit
        public static void exit(@Patch.Return(readOnly = false) int result) {
            result = ControllerItemMenu.screenSize(result, true);
        }
    }

    @Patch(className = "zombie.core.Core", methodName = "getScreenHeight", strictMatch = true)
    public static final class PanelHeight {
        @Patch.OnExit
        public static void exit(@Patch.Return(readOnly = false) int result) {
            result = ControllerItemMenu.screenSize(result, false);
        }
    }
}
