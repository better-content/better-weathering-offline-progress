package com.bettercontent.betterweatheringofflineprogress.mixin;

import java.util.List;
import com.ordana.immersive_weathering.data.position_tests.IPositionRuleTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = {"com.ordana.immersive_weathering.data.position_tests.AndTest", "com.ordana.immersive_weathering.data.position_tests.OrTest", "com.ordana.immersive_weathering.data.position_tests.NandTest"}, remap = false)
public interface CompositePredicateAccessor {
    @Accessor("predicates") List<IPositionRuleTest> sampler$children();
}
