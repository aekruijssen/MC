package akru.modid.screen;

import akru.modid.blockentity.PrintingPressBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

public class PressInventoryAdapter implements Inventory {
    private final PrintingPressBlockEntity be;

    public PressInventoryAdapter(PrintingPressBlockEntity be) {
        this.be = be;
    }

    public PrintingPressBlockEntity getBlockEntity() {
        return be;
    }

    @Override
    public int size() {
        return be.getItems().size();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < size(); i++) {
            if (!getStack(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getStack(int slot) {
        return be.getItems().get(slot);
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        ItemStack result = net.minecraft.inventory.Inventories.splitStack(be.getItems(), slot, amount);
        if (!result.isEmpty()) markDirty();
        return result;
    }

    @Override
    public ItemStack removeStack(int slot) {
        ItemStack result = net.minecraft.inventory.Inventories.removeStack(be.getItems(), slot);
        markDirty();
        return result;
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        be.getItems().set(slot, stack);
        if (stack.getCount() > getMaxCountPerStack()) {
            stack.setCount(getMaxCountPerStack());
        }
        markDirty();
    }

    @Override
    public void markDirty() {
        be.markDirty();
        if (be.getWorld() != null) {
            be.getWorld().updateListeners(be.getPos(), be.getCachedState(), be.getCachedState(), 3);
        }
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        return true;
    }

    @Override
    public void clear() {
        for (int i = 0; i < size(); i++) setStack(i, ItemStack.EMPTY);
    }
}