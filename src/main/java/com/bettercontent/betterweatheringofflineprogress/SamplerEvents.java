package com.bettercontent.betterweatheringofflineprogress;

import java.util.Map;
import com.bettercontent.betterweatheringofflineprogress.diagnostics.PlaytestDiagnostics;
import com.bettercontent.betterweatheringofflineprogress.diagnostics.PlaytestLog;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SamplerEvents {
    private static final Map<ResourceKey<Level>, Set<Long>> PENDING = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Set<Long>> DEFERRED_UNLOAD_SAVES = new ConcurrentHashMap<>();

    private static final Map<ResourceKey<Level>, Map<Long, ExposureClock>> WAITING = new ConcurrentHashMap<>();

    private static Map<Long, ExposureClock> waiting(ServerLevel level) {
        return WAITING.computeIfAbsent(level.dimension(), ignored -> new ConcurrentHashMap<>());
    }

    private SamplerEvents() {
    }

    @SubscribeEvent
    public static void onChunkDataLoad(final ChunkDataEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        deferred(level).remove(event.getChunk().getPos().toLong());
        ChunkExposureData.load(level, event.getChunk(), event.getData());
    }

    @SubscribeEvent
    public static void onChunkLoad(final ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        final ExposureClock now = ExposureSavedData.get(level).clock();
        if (event.isNewChunk() || !ChunkExposureData.initialized(level, chunk)) {
            ChunkExposureData.write(level, chunk, now);
            return;
        }
        pending(level).add(chunk.getPos().toLong());
    }

    @SubscribeEvent
    public static void onLevelTick(final TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.level instanceof ServerLevel level)) return;
        final ExposureSavedData exposure = ExposureSavedData.get(level);
        exposure.advance(level);
        final Set<Long> positions = PENDING.remove(level.dimension());
        if (positions == null || positions.isEmpty()) return;
        final ExposureClock now = exposure.clock();
        int sampled = 0, unavailable = 0, skipped = 0;
        for (long packedPos : positions) {
            ExposureClock debt = waiting(level).get(packedPos);
            if (debt != null && Math.floorMod(level.getGameTime() + Long.hashCode(packedPos), 20) != 0) {
                pending(level).add(packedPos);
                continue;
            }
            final ChunkPos pos = new ChunkPos(packedPos);
            final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) { pending(level).add(packedPos); unavailable++; continue; }
            if (!ChunkExposureData.initialized(level, chunk)) { unavailable++; continue; }
            final ExposureClock elapsed = debt != null ? debt : now.subtractClamped(ChunkExposureData.read(level, chunk));
            if (SamplerConfig.ENABLED.get() && elapsed.total() >= SamplerConfig.MINIMUM_UNLOADED_TICKS.get()) {
                if (!EndpointSampler.sample(level, chunk, elapsed)) {
                    waiting(level).put(packedPos, elapsed);
                    pending(level).add(packedPos);
                    unavailable++;
                    continue;
                }
                sampled++;
            } else skipped++;
            waiting(level).remove(packedPos);
            ChunkExposureData.write(level, chunk, now);
        }
        if (PlaytestDiagnostics.LOG.enabled("catchup")) {
            final int sampledCount = sampled, unavailableCount = unavailable, skippedCount = skipped;
            PlaytestDiagnostics.LOG.debug("catchup", "weathering.pending_batch", PlaytestLog.Context.server(level.dimension().location().toString(), level.getGameTime()),
                "observed", "queue_drained", () -> PlaytestLog.fields("visited", positions.size(), "sampled", sampledCount,
                    "unavailable", unavailableCount, "disabled_or_below_minimum", skippedCount));
        }
    }

    @SubscribeEvent
    public static void onChunkSave(final ChunkDataEvent.Save event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        final long position = chunk.getPos().toLong();
        ExposureClock debt = waiting(level).get(position);
        if (debt != null) {
            ChunkExposureData.recordForSave(level, chunk, ExposureSavedData.get(level).clock().subtractClamped(debt));
        } else if (!pending(level).contains(position) && !deferred(level).contains(position)) {
            ChunkExposureData.recordForSave(level, chunk, ExposureSavedData.get(level).clock());
        }
        ChunkExposureData.save(level, chunk, event.getData());
    }

    @SubscribeEvent
    public static void onChunkUnload(final ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        final long position = chunk.getPos().toLong();
        if (pending(level).remove(position)) {
            // If unloading wins the race with the first level tick, keep the
            // old snapshot so this elapsed exposure remains available later.
            ExposureClock debt = waiting(level).remove(position);
            if (debt != null) ChunkExposureData.write(level, chunk, ExposureSavedData.get(level).clock().subtractClamped(debt));
            deferred(level).add(position);
        } else {
            ChunkExposureData.write(level, chunk, ExposureSavedData.get(level).clock());
        }
    }

    private static Set<Long> pending(final ServerLevel level) {
        return queue(PENDING, level.dimension());
    }

    private static Set<Long> deferred(final ServerLevel level) {
        return queue(DEFERRED_UNLOAD_SAVES, level.dimension());
    }

    public static void stopped() {
        WAITING.clear();
        PENDING.clear();
        DEFERRED_UNLOAD_SAVES.clear();
    }

    static <K> Set<Long> queue(final Map<K, Set<Long>> queues, final K key) {
        return queues.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet());
    }
}
