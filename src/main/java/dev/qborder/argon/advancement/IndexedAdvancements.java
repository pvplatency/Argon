package dev.qborder.argon.advancement;

import net.minecraft.advancements.triggers.CriterionTrigger;

public interface IndexedAdvancements {
    TriggerIndex<?, ?> argonAdv$index(CriterionTrigger<?> trigger);

    void argonAdv$putIndex(CriterionTrigger<?> trigger, TriggerIndex<?, ?> index);
}
