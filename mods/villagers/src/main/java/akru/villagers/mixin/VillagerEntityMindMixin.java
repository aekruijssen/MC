package akru.villagers.mixin;

import akru.villagers.villager.VillagerHooks;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.village.TradeOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets villagers' minds affect breeding, trade prices and trading. */
@Mixin(VillagerEntity.class)
public abstract class VillagerEntityMindMixin {
	@Inject(method = "isReadyToBreed", at = @At("HEAD"), cancellable = true)
	private void villagers$isReadyToBreed(CallbackInfoReturnable<Boolean> cir) {
		if (!VillagerHooks.allowBreeding((VillagerEntity) (Object) this)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "prepareOffersFor", at = @At("RETURN"))
	private void villagers$adjustPrices(PlayerEntity player, CallbackInfo ci) {
		VillagerHooks.adjustPrices((VillagerEntity) (Object) this, player);
	}

	@Inject(method = "afterUsing", at = @At("HEAD"))
	private void villagers$afterTrade(TradeOffer offer, CallbackInfo ci) {
		VillagerEntity self = (VillagerEntity) (Object) this;
		VillagerHooks.onTrade(self, self.getCustomer(), offer);
	}
}
