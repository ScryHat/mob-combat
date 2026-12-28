package dev.waywardrealms.mobcombat.mixin;

import dev.waywardrealms.mobcombat.Combatant;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.ExecuteCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExecuteCommand.class)
public abstract class ExecuteSummonMixin {
    // A first-tick natural spawn or freshly loaded mob is not an authored summon.
    @Inject(method = "spawnEntityAndRedirect", at = @At("RETURN"))
    private static void wayward$markSummon(CallbackInfoReturnable<CommandSourceStack> cir) {
        var source = cir.getReturnValue();
        if (source.getEntity() instanceof Combatant combatant) {
            combatant.waywardDungeonRank().markExecuteSummon(source.getLevel().getGameTime());
        }
    }
}
