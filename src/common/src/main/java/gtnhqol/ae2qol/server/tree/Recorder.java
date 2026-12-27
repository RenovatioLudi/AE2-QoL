package gtnhqol.ae2qol.server.tree;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a crafting calculation did, step by step, kept while AE2 runs it. AE2 (unlike GTNH's AE2) keeps only totals, so
 * the crafting tree is noted on the way. A branch AE2 tries and throws away is taken back with it.
 *
 * <p>No Minecraft in here: nodes, patterns and items are plain objects (tools/unit.sh tests it).
 */
public final class Recorder {

    /** One place in the tree where something is asked for. */
    public static final class Node {
        public final Object what;
        /** How many items one unit of {@link #requested} is. */
        public final long unit;
        public final boolean substitution;
        public long requested;
        public final Map<Object, Long> stored = new LinkedHashMap<>();
        public final Map<Object, Long> byproducts = new LinkedHashMap<>();
        public long emitted;
        public long missing;
        public final List<Process> processes = new ArrayList<>();

        Node(Object what, long unit, boolean substitution) {
            this.what = what;
            this.unit = unit;
            this.substitution = substitution;
        }
    }

    /** One pattern used for a node. */
    public static final class Process {
        public final Object pattern;
        public long times;
        public final List<Node> inputs = new ArrayList<>();

        Process(Object pattern) {
            this.pattern = pattern;
        }
    }

    private static final class Frame {
        final Node node;
        Process process;

        Frame(Node node) {
            this.node = node;
        }
    }

    private record Mark(int journal, int depth) {
    }

    private final Map<Object, Node> nodes = new IdentityHashMap<>();
    private final Map<Object, Process> processes = new IdentityHashMap<>();
    /** Crafted items nobody has taken yet: what a later extraction takes is a byproduct, not network stock. */
    private final Map<Object, Long> pool = new HashMap<>();
    private final List<Frame> stack = new ArrayList<>();
    /** Undo steps, kept only while AE2 is trying a branch it may throw away. */
    private final List<Runnable> journal = new ArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private Node root;

    public Node root() {
        return root;
    }

    public void enter(Object key, Object what, long unit, boolean substitution, long requested) {
        Node node = nodes.get(key);
        if (node == null) {
            node = new Node(what, unit, substitution);
            nodes.put(key, node);
            if (stack.isEmpty()) {
                root = node;
            } else {
                Process process = top().process;
                if (process != null) process.inputs.add(node);
            }
        }
        Node n = node;
        n.requested += requested;
        undo(() -> n.requested -= requested);
        stack.add(new Frame(n));
    }

    public void exit() {
        if (!stack.isEmpty()) stack.remove(stack.size() - 1);
    }

    /** The node on top is about to run a pattern {@code times} times. */
    public void crafting(Object key, Object pattern, long times) {
        if (stack.isEmpty()) return;
        Frame frame = top();
        Process process = processes.get(key);
        if (process == null) {
            process = new Process(pattern);
            processes.put(key, process);
            frame.node.processes.add(process);
        }
        Process p = process;
        p.times += times;
        undo(() -> p.times -= times);
        frame.process = p;
    }

    public void stored(Object what, long items) {
        if (stack.isEmpty() || items <= 0) return;
        Node node = top().node;
        long byproduct = Math.min(pool.getOrDefault(what, 0L), items);
        if (byproduct > 0) {
            add(pool, what, -byproduct);
            add(node.byproducts, what, byproduct);
        }
        if (items > byproduct) add(node.stored, what, items - byproduct);
    }

    public void emitted(long items) {
        if (stack.isEmpty()) return;
        Node node = top().node;
        node.emitted += items;
        undo(() -> node.emitted -= items);
    }

    public void missing(long items) {
        if (stack.isEmpty() || items <= 0) return;
        Node node = top().node;
        node.missing += items;
        undo(() -> node.missing -= items);
    }

    /** A pattern's outputs (and returned containers) entered the simulated inventory. */
    public void produced(Object what, long items) {
        add(pool, what, items);
    }

    /** The node took what was just crafted for it. */
    public void taken(Object what, long items) {
        long held = Math.min(pool.getOrDefault(what, 0L), items);
        if (held > 0) add(pool, what, -held);
    }

    /** AE2 starts a try it can throw away. Ended by {@link #applied} or {@link #discarded}. */
    public void attempt() {
        marks.add(new Mark(journal.size(), stack.size()));
    }

    public void applied() {
        if (marks.isEmpty()) return;
        marks.remove(marks.size() - 1);
        if (marks.isEmpty()) journal.clear();
    }

    public void discarded() {
        if (marks.isEmpty()) return;
        Mark mark = marks.remove(marks.size() - 1);
        while (stack.size() > mark.depth()) stack.remove(stack.size() - 1);
        while (journal.size() > mark.journal()) journal.remove(journal.size() - 1).run();
    }

    private Frame top() {
        return stack.get(stack.size() - 1);
    }

    private void add(Map<Object, Long> map, Object what, long by) {
        long sum = map.getOrDefault(what, 0L) + by;
        if (sum == 0) map.remove(what);
        else map.put(what, sum);
        undo(() -> {
            long back = map.getOrDefault(what, 0L) - by;
            if (back == 0) map.remove(what);
            else map.put(what, back);
        });
    }

    private void undo(Runnable step) {
        if (!marks.isEmpty()) journal.add(step);
    }
}
