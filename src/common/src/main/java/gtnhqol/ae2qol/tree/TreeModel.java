package gtnhqol.ae2qol.tree;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The layout, status, scrolling and search of the crafting tree, as GTNH's GuiCraftingTree does them. Positions are in
 * tree pixels. No Minecraft here, so test/unit can run it.
 */
public final class TreeModel {

    public static final int X_SPACING = 24;
    private static final int REQUEST_STEP_SPACING = 10;
    private static final int STEP_REQUEST_SPACING = 12;
    private static final int SIZE = 16;

    /** A tile: something asked for, or one step of meeting it. */
    public static final class Node {

        public final boolean request;
        /** What the screen draws here. */
        public final Object data;
        /** What the search looks in: the item's name, or the kind of step. */
        private final String text;
        private final List<Node> children = new ArrayList<>(1);
        private Node parent;
        private int subtreeWidth;

        public int x;
        public int y;
        public boolean visible = true;
        public boolean collapsed;
        public boolean missing;
        public boolean hasMissing;

        public Node(boolean request, Object data, String text, boolean missing) {
            this.request = request;
            this.data = data;
            this.text = text.toLowerCase(Locale.ROOT);
            this.missing = missing;
        }

        public void add(Node child) {
            child.parent = this;
            children.add(child);
        }

        public Node parent() {
            return parent;
        }

        public boolean hasChildren() {
            return !children.isEmpty();
        }
    }

    /** Parents come before their children, level by level, hidden ones included. */
    private final List<Node> all = new ArrayList<>();
    /** The visible nodes by row, each row left to right. */
    private final TreeMap<Integer, List<Node>> rows = new TreeMap<>();
    public int treeWidth;
    public int treeHeight;

    public float scrollX = -8;
    public float scrollY = -8;
    public float zoom = 1;

    private String search = "";
    private final List<Node> matches = new ArrayList<>();
    private int matchIndex = -1;
    private Node current;

    public TreeModel(Node root) {
        all.add(root);
        for (int i = 0; i < all.size(); i++) all.addAll(all.get(i).children);
        for (int i = all.size() - 1; i >= 0; i--) {
            Node node = all.get(i);
            node.hasMissing |= node.missing;
            if (node.parent != null) {
                node.parent.hasMissing |= node.hasMissing;
                if (!node.request && node.missing) node.parent.missing = true;
            }
        }
        layout();
    }

    public void layout() {
        for (int i = all.size() - 1; i >= 0; i--) {
            Node node = all.get(i);
            int width = 0;
            if (!node.collapsed) {
                for (Node child : node.children) width += child.subtreeWidth;
            }
            node.subtreeWidth = Math.max(X_SPACING, width);
        }
        rows.clear();
        treeWidth = treeHeight = 0;
        for (Node node : all) {
            node.visible = node.parent == null || node.parent.visible && !node.parent.collapsed;
            if (!node.visible) continue;
            rows.computeIfAbsent(node.y, ignored -> new ArrayList<>()).add(node);
            treeWidth = Math.max(treeWidth, node.x + SIZE);
            treeHeight = Math.max(treeHeight, node.y + SIZE);
            int childX = node.x;
            int childY = node.y + SIZE + (node.request ? REQUEST_STEP_SPACING : STEP_REQUEST_SPACING);
            for (Node child : node.children) {
                child.x = childX;
                child.y = childY;
                childX += child.subtreeWidth;
            }
        }
    }

    /** The visible nodes by row, top row first. */
    public SortedMap<Integer, List<Node>> rows() {
        return Collections.unmodifiableSortedMap(rows);
    }

    /** The node whose outline is at this point of the tree, or null. */
    public Node at(float x, float y) {
        for (List<Node> row : rows.subMap((int) y - 24, (int) y + 4).values()) {
            for (Node node : row) {
                if (node.x - 3 > x) break;
                if (x < node.x + 21 && y >= node.y - 3 && y < node.y + 21) return node;
            }
        }
        return null;
    }

    /** Keeps the scroll inside the tree, for an area of this size. */
    public void clamp(int areaWidth, int areaHeight) {
        scrollX = clamp(scrollX, -areaWidth / zoom + 4, treeWidth - 4);
        scrollY = clamp(scrollY, -areaHeight / zoom + 4, treeHeight - 4);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    /** The mouse moved by this many screen (GUI) pixels while dragging. */
    public void drag(float dx, float dy, int areaWidth, int areaHeight) {
        scrollX -= dx / zoom;
        scrollY -= dy / zoom;
        clamp(areaWidth, areaHeight);
    }

    /**
     * Whole wheel notches over the area, positive up; the mouse is relative to the area's corner. Plain scrolls, Shift
     * goes sideways, Ctrl zooms around the mouse.
     */
    public void wheel(float mouseX, float mouseY, int notches, boolean shift, boolean ctrl, int areaWidth,
            int areaHeight) {
        if (shift) {
            scrollX -= notches * areaWidth / (5F * zoom);
            scrollX = clamp(scrollX, -areaWidth / zoom + 4, treeWidth - 4);
        } else if (ctrl) {
            float old = zoom;
            zoom = clamp(zoom * (float) Math.pow(1.4, notches), 0.1f, 8.0f);
            scrollX += mouseX / old - mouseX / zoom;
            scrollY += mouseY / old - mouseY / zoom;
        } else {
            scrollY -= notches * areaHeight / (5F * zoom);
            scrollY = clamp(scrollY, -areaHeight / zoom + 4, treeHeight - 4);
        }
    }

    /** Collapses every request with nothing missing at or below it, opens the rest and goes back to the start. */
    public void hideAvailable() {
        for (Node node : all) {
            if (node.request) node.collapsed = !node.hasMissing && node.hasChildren();
        }
        layout();
        scrollX = scrollY = -8;
    }

    public void toggle(Node node) {
        node.collapsed = !node.collapsed;
        layout();
    }

    /** Starts a search and goes to its first match. */
    public void search(String text) {
        search = text.toLowerCase(Locale.ROOT);
        current = null;
        matchIndex = -1;
        matches.clear();
        if (search.isEmpty()) return;
        for (Node node : all) {
            if (node.text.contains(search)) matches.add(node);
        }
        next(true);
    }

    /** Goes to the next or previous match, opening the branches above it. */
    public void next(boolean forward) {
        if (matches.isEmpty()) return;
        if (forward) {
            matchIndex = matchIndex + 1 >= matches.size() ? 0 : matchIndex + 1;
        } else {
            matchIndex = (matchIndex <= 0 ? matches.size() : matchIndex) - 1;
        }
        current = matches.get(matchIndex);
        for (Node node = current.parent; node != null; node = node.parent) node.collapsed = false;
        layout();
        scrollX = current.x - SIZE;
        scrollY = current.y - SIZE;
    }

    public boolean isMatch(Node node) {
        return !search.isEmpty() && matches.contains(node);
    }

    public boolean isCurrent(Node node) {
        return node == current;
    }

    /**
     * A tile's count, as GTNH's ReadableNumberConverter writes it in four characters: whole below 10000, then in
     * thousands with a letter, one decimal when it fits, cut rather than rounded.
     */
    public static String shortCount(long number) {
        String whole = Long.toString(number);
        if (whole.length() <= 4) return whole;
        long base = number;
        double last = base * 1000.0;
        int exponent = -1;
        int size = whole.length();
        while (size > 4) {
            last = base;
            base /= 1000;
            exponent++;
            size = Long.toString(base).length() + 1;
        }
        char letter = "kMGTPE".charAt(exponent);
        DecimalFormat format = new DecimalFormat(".#;0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.DOWN);
        String precise = format.format(last / 1000) + letter;
        return precise.length() <= 4 ? precise : Long.toString(base) + letter;
    }

    /** The plan's bytes as GTNH's Platform.formatByteDouble writes them. */
    public static String bytes(double n) {
        String[] units = {"B", "KB", "MB", "GB", "TB", "PB", "EB"};
        int unit = 0;
        while (unit < units.length - 1 && n >= 1024) {
            n /= 1024;
            unit++;
        }
        return new DecimalFormat("#.##").format(n) + " " + units[unit];
    }
}
