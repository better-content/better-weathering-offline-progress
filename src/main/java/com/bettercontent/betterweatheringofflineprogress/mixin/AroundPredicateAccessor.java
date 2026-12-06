package com.bettercontent.betterweatheringofflineprogress.mixin;

import com.ordana.immersive_weathering.data.position_tests.IPositionRuleTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.ordana.immersive_weathering.data.position_tests.HasAroundTest", remap = false)
public interface AroundPredicateAccessor {
    @Accessor("predicate") IPositionRuleTest sampler$child();
}
