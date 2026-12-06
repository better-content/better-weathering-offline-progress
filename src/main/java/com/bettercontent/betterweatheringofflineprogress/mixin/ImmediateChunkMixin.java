package com.bettercontent.betterweatheringofflineprogress.mixin;

import com.bettercontent.betterweatheringofflineprogress.ImmediateChunks;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class ImmediateChunkMixin {
    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), cancellable = true, require = 1)
    private void sampler$immediate(int x, int z, ChunkStatus status, boolean required, CallbackInfoReturnable<ChunkAccess> result) {
        ImmediateChunks access = ImmediateChunks.forSource((ServerChunkCache)(Object)this);
        if (access == null) return;
        ChunkAccess chunk = access.chunk(x, z);
        if (chunk == null && required) throw new ImmediateChunks.Unavailable(x, z);
        result.setReturnValue(chunk);
    }
}
