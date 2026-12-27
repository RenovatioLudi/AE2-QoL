package gtnhqol.ae2qol;

import java.util.ArrayList;
import java.util.List;

/** Encoded entries packed into as few messages as a byte limit allows. */
public final class Batches {

    private Batches() {
    }

    /** Keeps the order; an entry too big for a message of its own is left out. */
    public static List<List<byte[]>> split(List<byte[]> entries, int limit) {
        List<List<byte[]>> batches = new ArrayList<>();
        List<byte[]> batch = new ArrayList<>();
        int size = 0;
        for (byte[] entry : entries) {
            if (entry.length > limit) continue;
            if (size + entry.length > limit) {
                batches.add(batch);
                batch = new ArrayList<>();
                size = 0;
            }
            batch.add(entry);
            size += entry.length;
        }
        if (!batch.isEmpty()) batches.add(batch);
        return batches;
    }
}
