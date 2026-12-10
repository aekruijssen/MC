package akru.villagers.mixin;

import akru.villagers.villager.VillagerTracker;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notices villager births so the baby gets its parents and family name. */
@Mixin(VillagerEntity.class)
public abstract class VillagerEntityMixin {
	@Inject(method = "createChild(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/passive/PassiveEntity;)Lnet/minecraft/entity/passive/VillagerEntity;", at = @At("RETURN"))
	private void villagers$onCreateChild(ServerWorld world, PassiveEntity other, CallbackInfoReturnable<VillagerEntity> cir) {
		VillagerEntity child = cir.getReturnValue();
		if (child != null) {
			VillagerTracker.onChildCreated((VillagerEntity) (Object) this, other, child);
		}
	}
}
