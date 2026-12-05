package oldpoint.viewpoint;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;
import zombie.inventory.ItemContainer;
import zombie.iso.IsoGridSquare;
import zombie.iso.IsoObject;

/** Groups only candidates already accepted by VP's reach/safehouse checks on the focused square. */
public final class ControllerLootGroup {
    private static Access access;
    private static boolean failed;
    private static boolean restoreSingleTarget;
    private static final ArrayList<IsoObject> empty = new ArrayList<>();
    private static ArrayList<IsoObject> objects = empty;
    private static IsoGridSquare square;
    private static final ArrayList<IsoObject> nextObjects = new ArrayList<>();
    private static final ArrayList<ItemContainer> nextContainers = new ArrayList<>();
    private static final ThreadLocal<Boolean> selecting = new ThreadLocal<>();

    private ControllerLootGroup() {}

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

    private static final class Access {
        final Class<?> targets = Class.forName("viewpoint.interact.LootTargets");
        final Class<?> target = Class.forName("viewpoint.interact.LootTargets$Target");
        final Field found = field(targets, "found");
        final Field kind = field(target, "kind"), at = field(target, "square");
        final Field object = field(target, "object"), locked = field(target, "locked");
        final Field containers = field(target, "containers");
        final Method furniture = method(Class.forName("viewpoint.interact.FurnitureMode"), "on");
        final Method forget = method(Class.forName("viewpoint.interact.InteractActions"), "forget");
        Access() throws ReflectiveOperationException {}

        @SuppressWarnings("unchecked")
        List<ItemContainer> containers(Object value) throws IllegalAccessException {
            return (List<ItemContainer>) containers.get(value);
        }
    }

    public static Object combine(Object selected) {
        if (!Bridge.controllerItemMenuActive() || selected == null || failed) {
            objects = empty;
            square = null;
            return selected;
        }
        try {
            if (access == null) {
                access = new Access();
            }
            Access a = access;
            int kind = a.kind.getInt(selected);
            IsoGridSquare at = (IsoGridSquare) a.at.get(selected);
            IsoPlayer player = IsoPlayer.players[0];
            IsoGridSquare from = player == null ? null : player.getCurrentSquare();
            if ((kind != 2 && kind != 4) || at == null || from == null || a.locked.getBoolean(selected)
                    || Boolean.TRUE.equals(a.furniture.invoke(null))
                    || (from != at && !from.canReachTo(at))) {
                objects = empty;
                square = null;
                return selected;
            }
            nextObjects.clear();
            nextContainers.clear();
            for (Object candidate : (List<?>) a.found.get(null)) {
                int candidateKind = a.kind.getInt(candidate);
                if (a.at.get(candidate) != at || (candidateKind != 2 && candidateKind != 4)
                        || a.locked.getBoolean(candidate)) {
                    continue;
                }
                IsoObject object = (IsoObject) a.object.get(candidate);
                if (object != null && !nextObjects.contains(object)) {
                    nextObjects.add(object);
                }
                for (ItemContainer container : a.containers(candidate)) {
                    if (container != null && !nextContainers.contains(container)) {
                        nextContainers.add(container);
                    }
                }
            }
            // Only the ephemeral selected target's Java list changes; no world object or inventory is modified.
            List<ItemContainer> containers = a.containers(selected);
            containers.clear();
            containers.addAll(nextContainers);
            restoreSingleTarget = true;
            if (square != at || !objects.equals(nextObjects)) {
                objects = new ArrayList<>(nextObjects);
                square = at;
                a.forget.invoke(null);
            }
            nextObjects.clear();
            nextContainers.clear();
            return selected;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            objects = empty;
            square = null;
            System.out.println("[OldPoint] controller square grouping unavailable: " + error);
            return selected;
        }
    }

    public static ArrayList<IsoObject> objects(IsoObject primary) {
        return Bridge.controllerItemMenuActive() && primary != null && primary.getSquare() == square
                && objects.contains(primary) ? objects : empty;
    }

    public static boolean same(Object first, Object second, boolean original) {
        if (selecting.get() != null) {
            return original;
        }
        if (!Bridge.controllerItemMenuActive()) {
            if (restoreSingleTarget) {
                restoreSingleTarget = false;
                return false; // Rebuild VP's cached target once when returning to mouse or another camera mode.
            }
            return original;
        }
        if (!original || access == null || failed) {
            return original;
        }
        try {
            return access.containers(first).equals(access.containers(second));
        } catch (IllegalAccessException error) {
            return false;
        }
    }

    public static void beginSelection() {
        selecting.set(Boolean.TRUE);
    }

    public static void finishSelection(Object result) {
        selecting.remove();
        combine(result);
    }

    @Patch(className = "viewpoint.interact.LootTargets", methodName = "aimed", strictMatch = false)
    public static final class GroupPatch {
        @Patch.OnEnter
        public static void enter() {
            ControllerLootGroup.beginSelection();
        }

        @Patch.OnExit(onThrowable = Throwable.class)
        public static void exit(@Patch.Return Object result) {
            ControllerLootGroup.finishSelection(result);
        }
    }

    @Patch(className = "viewpoint.interact.LootTargets$Target", methodName = "same", strictMatch = true)
    public static final class SamePatch {
        @Patch.OnExit
        public static void exit(@Patch.This Object first, @Patch.Argument(0) Object second,
                @Patch.Return(readOnly = false) boolean result) {
            result = ControllerLootGroup.same(first, second, result);
        }
    }
}
