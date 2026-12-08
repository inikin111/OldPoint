package oldpoint.viewpoint;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;
import zombie.core.Translator;
import zombie.inventory.InventoryItem;
import zombie.inventory.ItemContainer;
import zombie.inventory.types.InventoryContainer;
import zombie.ui.TextManager;

/** A second VP row model. The world menu retains its own model and pending action. */
public final class BackpackPanel {
    private static ItemContainer bag;
    private static InventoryItem selected;
    private static Native vp;
    private static boolean failed, drawingLeft;
    private static int rightX, rightY, width, rowIndex = 1;
    private static long signature;
    private static final ArrayList<ItemContainer> carried = new ArrayList<>();
    private static final ArrayList<ItemContainer> scan = new ArrayList<>();
    private static final ArrayList<Integer> headers = new ArrayList<>();

    private BackpackPanel() {}

    private static void addBag(InventoryItem item) {
        if (item instanceof InventoryContainer pack && !scan.contains(pack.getInventory())) {
            scan.add(pack.getInventory());
        }
    }

    static ItemContainer update(IsoPlayer player, boolean cycle) {
        scan.clear();
        scan.add(player.getInventory());
        var worn = player.getWornItems();
        for (int i = 0; i < worn.size(); i++) {
            addBag(worn.getItemByIndex(i));
        }
        addBag(player.getPrimaryHandItem());
        addBag(player.getSecondaryHandItem());
        if (!carried.equals(scan)) {
            carried.clear();
            carried.addAll(scan);
            headers.clear();
            if (vp != null) {
                vp.dirty = true;
            }
        }
        scan.clear();
        int index = Math.max(0, carried.indexOf(bag));
        bind(carried.get(cycle ? (index + 1) % carried.size() : index));
        return bag;
    }

    public static void bind(ItemContainer container) {
        if (container == null) {
            carried.clear();
            headers.clear();
        }
        if (container != bag) {
            bag = container;
            selected = null;
            rowIndex = 1;
            if (vp != null) {
                vp.dirty = true;
            }
        }
    }

    public static InventoryItem selected() {
        return selected != null && bag != null && selected.getContainer() == bag ? selected : null;
    }

    static boolean isCurrentBag(Object container) {
        return drawingLeft && container == bag;
    }

    static boolean drawingPlayerColumn() {
        return drawingLeft;
    }

    @Patch(className = "viewpoint.interact.LootMenu", methodName = "chosen", strictMatch = true)
    public static final class FocusedItem {
        @Patch.OnExit
        public static void exit(@Patch.Return(readOnly = false) InventoryItem item) {
            if (Bridge.backpackItemFocused()) {
                item = BackpackPanel.selected();
            }
        }
    }

    static void focusFirst() {
        int section = carried.indexOf(bag);
        rowIndex = section >= 0 && section < headers.size() ? headers.get(section) + 1 : 1;
        selected = vp == null || vp.dirty ? null : vp.item(rowIndex);
    }

    static void move(int step) {
        if (vp != null && !vp.dirty && bag != null) {
            int next = rowIndex + step;
            if (headers.contains(next)) {
                next += step;
            }
            if (next >= 1 && next < vp.list.size()) {
                rowIndex = next;
                bag = carried.get(sectionAt(next));
                selected = vp.item(next);
            }
        }
    }

    private static int sectionAt(int index) {
        int section = headers.size() - 1;
        while (section > 0 && headers.get(section) > index) {
            section--;
        }
        return section;
    }

    public static void bounds(int x, int y, int w) {
        if (!drawingLeft && rightX == 0) {
            rightX = x;
            rightY = y;
            width = w;
        }
    }

    static void begin() {
        rightX = 0;
    }

    public static boolean hideWorldKey() {
        return !drawingLeft && Bridge.backpackMenuShown() && ControllerLootNavigation.playerColumn;
    }

    // Called from advice inlined into Viewpoint's LootPanel.render().
    public static void draw() {
        if (failed || bag == null || rightX <= 0 || !Bridge.backpackMenuShown()) {
            return;
        }
        try {
            if (vp == null) {
                vp = new Native();
            }
            drawingLeft = true;
            vp.draw();
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            System.out.println("[OldPoint] VP backpack drawing failed: " + error);
        } finally {
            drawingLeft = false;
        }
    }

    private static Method method(Class<?> c, String name, Class<?>... args) throws ReflectiveOperationException {
        Method m = c.getDeclaredMethod(name, args);
        m.setAccessible(true);
        return m;
    }

    private static Field field(Class<?> c, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object create(Class<?> c, Class<?>[] types, Object... args) throws ReflectiveOperationException {
        Constructor<?> ctor = c.getDeclaredConstructor(types);
        ctor.setAccessible(true);
        return ctor.newInstance(args);
    }

    private static final class Native {
        final Class<?> rows = type("LootRows"), row = type("LootRows$Row"), panel = type("LootPanel");
        final Class<?> render = type("PanelRows"), keys = type("LootKeys"), style = type("MenuStyle");
        final Class<?> tm = TextManager.class, i = int.class;
        final Object model = create(rows, new Class<?>[0]);
        final List<?> list = (List<?>) field(rows, "rows").get(model);
        final Field cursor = field(rows, "selected"), items = field(row, "items"), icon = field(row, "icon");
        final Field container = field(row, "container"), count = field(row, "count");
        final Method recycle = method(rows,"recycle"), heading = method(rows,"heading",String.class);
        final Method group = method(rows,"group",IsoPlayer.class,List.class), choose = method(rows,"choose",InventoryItem.class);
        final Method contents = method(rows,"contents",long.class,ItemContainer.class);
        final Method bagIcon = method(type("ContainerMarks"),"icon",ItemContainer.class);
        final Method height = method(render,"height",row), body = method(panel,"panel",i,i,i,i);
        final Method paint = method(render,"draw",tm,rows,i,i,i,i,float[].class);
        final Method band = method(panel,"band",tm,List.class,i,i,i), bandHeight = method(panel,"bandHeight",List.class);
        final Method take = method(keys,"take",tm,i,i,i,boolean.class), room = method(keys,"takeRoom",tm);
        final Method px = method(style,"px",i), colour = method(type("InventorySettings"),"accentColour");
        final List<?> footer = List.of(create(type("LootKeys$Entry"), new Class<?>[]{String.class,String.class},
                "X", Translator.getText("UI_OldPoint_TransferAll")));
        final Field most = field(render, "most"), line = field(style, "line"), child = field(row, "child");
        final Method label = method(render, "label", tm, row), textWidth = method(style, "width", tm, String.class);
        final Method textDraw = method(style, "draw", tm, i, i, String.class, float.class, float.class,
                float.class, float.class);
        final Method indent = method(render, "childIndent", tm);
        boolean dirty = true;

        Native() throws ReflectiveOperationException {}

        Class<?> type(String name) throws ClassNotFoundException {
            return Class.forName("viewpoint.interact." + name);
        }

        InventoryItem item(int index) {
            try {
                if (index >= 1 && index < list.size()) {
                    List<?> stack = (List<?>) items.get(list.get(index));
                    if (!stack.isEmpty()) {
                        return (InventoryItem) stack.get(0);
                    }
                }
                return null;
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }

        void draw() throws ReflectiveOperationException {
            long stamp = 1;
            for (ItemContainer section : carried) {
                stamp = (long) contents.invoke(null, stamp * 31 + System.identityHashCode(section), section);
            }
            if (dirty || signature != stamp) {
                recycle.invoke(model);
                headers.clear();
                for (ItemContainer section : carried) {
                    headers.add(list.size());
                    InventoryItem owner = section.getContainingItem();
                    Object head = heading.invoke(model, owner == null ? Translator.getText("UI_OldPoint_CarriedItems")
                            : owner.getDisplayName());
                    container.set(head, section);
                    icon.set(head, owner == null ? bagIcon.invoke(null, section) : owner.getTex());
                    group.invoke(model, IsoPlayer.players[0], section.getItems());
                    count.setInt(head, section.getItems().size());
                }
                cursor.setInt(model, headers.get(carried.indexOf(bag)) + 1);
                if (selected() != null) {
                    choose.invoke(model, selected);
                }
                rowIndex = cursor.getInt(model);
                selected = item(rowIndex);
                signature = stamp;
                dirty = false;
            }
            TextManager text = TextManager.instance;
            int pad = (int) px.invoke(null, 4);
            // VP places the A cap at rightX - takeRoom, with one pad between cap and right panel.
            int leftEnd = rightX - (int) room.invoke(null, text) - pad;
            int w = Math.min(width, leftEnd - pad);
            if (w <= 0) {
                return;
            }
            int first = Math.max(0, Math.min(rowIndex - 5, list.size() - 12));
            int pinned = headers.get(sectionAt(first));
            boolean pin = pinned < first;
            int end = Math.min(list.size(), first + (pin ? 11 : 12));
            int total = 2 * pad + (int) bandHeight.invoke(null, footer);
            if (pin) {
                total += (int) height.invoke(null, list.get(pinned));
            }
            for (int n = first; n < end; n++) {
                total += (int) height.invoke(null, list.get(n));
            }
            int x = leftEnd - w;
            int y = Math.min(rightY, ControllerItemMenu.layoutHeight(ControllerItemMenu.realHeight, total) - total);
            body.invoke(null,x,y,w,total);
            float[] accent = (float[]) colour.invoke(null);
            cursor.setInt(model, ControllerLootNavigation.playerColumn ? rowIndex : -1);
            y += pad;
            if (pin) {
                paint.invoke(null,text,model,pinned,x,y,w,accent);
                y += (int) height.invoke(null,list.get(pinned));
            }
            for (int n = first; n < end; n++) {
                int h = (int) height.invoke(null,list.get(n));
                paintItem(text,n,x,y,w,h,pad,accent);
                if (ControllerLootNavigation.playerColumn && n == rowIndex) {
                    take.invoke(null,text,rightX,y,h,selected != null);
                }
                y += h;
            }
            band.invoke(null,text,footer,x,y,w);
        }

        void paintItem(TextManager text, int n, int x, int y, int w, int h, int pad, float[] accent)
                throws ReflectiveOperationException {
            Object entry = list.get(n);
            for (Object member : (List<?>) items.get(entry)) {
                if (!((InventoryItem) member).isEquipped()) {
                    continue;
                }
                int oldWidth = most.getInt(null);
                try {
                    int reserve = (int) textWidth.invoke(null, text, " E");
                    most.setInt(null, Math.max(1, Math.min(oldWidth, w) - reserve));
                    paint.invoke(null,text,model,n,x,y,w,accent);
                    String name = (String) label.invoke(null, text, entry);
                    int textX = x + 2 * (int) px.invoke(null, 12) + h - pad;
                    if (child.getBoolean(entry)) {
                        textX += (int) indent.invoke(null, text);
                    }
                    textX += (int) textWidth.invoke(null, text, name);
                    textDraw.invoke(null, text, textX, y + (h - line.getInt(null)) / 2, " E",
                            0.35f, 0.95f, 0.4f, 1.0f);
                } finally {
                    most.setInt(null, oldWidth);
                }
                return;
            }
            paint.invoke(null,text,model,n,x,y,w,accent);
        }
    }
}
