package com.bettercontent.betterweatheringofflineprogress;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;

/** Server-thread-only scope for native predicates which require a real Level. */
public final class ImmediateChunks {
    public static final class Unavailable extends RuntimeException {
        public Unavailable(int x, int z) { super("Weathering chunk not immediately available: " + x + "," + z); }
    }

    private static final ThreadLocal<ImmediateChunks> ACTIVE = new ThreadLocal<>();
    private final ServerChunkCache source;
    private final int x, z;
    private final LevelChunk[] halo = new LevelChunk[9];

    ImmediateChunks(ServerChunkCache source, int x, int z) {
        this.source = source;
        this.x = x;
        this.z = z;
    }

    static boolean ready(int x, int z, java.util.function.BiPredicate<Integer,Integer> probe) {
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (!probe.test(x + dx, z + dz)) return false;
        }
        return true;
    }

    boolean open() {
        if (!ready(x, z, (cx, cz) -> (halo[index(cx, cz)] = source.getChunkNow(cx, cz)) != null)) return false;
        ACTIVE.set(this);
        return true;
    }

    void close() { ACTIVE.remove(); }

    public static ImmediateChunks forSource(ServerChunkCache source) {
        ImmediateChunks access = ACTIVE.get();
        return access != null && access.source == source ? access : null;
    }

    private int index(int cx, int cz) { return (cz - z + 1) * 3 + cx - x + 1; }

    public LevelChunk chunk(int cx, int cz) {
        return Math.abs(cx - x) <= 1 && Math.abs(cz - z) <= 1 ? halo[index(cx, cz)] : source.getChunkNow(cx, cz);
    }
}
