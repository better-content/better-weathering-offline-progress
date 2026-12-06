package com.bettercontent.betterweatheringofflineprogress;

import net.minecraft.world.level.ChunkPos;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImmediateChunksTest {
    @Test void missingEdgeOrCornerDefersUntilAvailable() {
        Set<Long> available = new HashSet<>();
        for (int z = -2; z <= 0; z++) for (int x = -1; x <= 1; x++) available.add(ChunkPos.asLong(x,z));
        for (long required : Set.copyOf(available)) {
            available.remove(required);
            assertFalse(ImmediateChunks.ready(0,-1,(x,z) -> available.contains(ChunkPos.asLong(x,z))));
            available.add(required);
            assertTrue(ImmediateChunks.ready(0,-1,(x,z) -> available.contains(ChunkPos.asLong(x,z))));
        }
    }
}
