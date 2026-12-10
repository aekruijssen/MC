package akru.modid.screen;

import akru.modid.blockentity.PrintingPressBlockEntity;
import akru.modid.registry.ModScreenHandlers;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.network.PacketByteBuf;

public class PrintingPressScreenHandler extends ScreenHandler {

    private final BlockPos pos;

    public BlockPos getPos() { return pos; }

    private final Inventory inventory;
    private net.minecraft.screen.PropertyDelegate propertyDelegate = null;

    // CLIENT ctor: called from ScreenHandlerType factory with PacketByteBuf (Extended)
    public PrintingPressScreenHandler(int syncId, PlayerInventory playerInv, PacketByteBuf buf) {
        this(syncId, playerInv, buf.readBlockPos());
    }

    // SERVER ctor: called from BlockEntity#createMenu
    public PrintingPressScreenHandler(int syncId, PlayerInventory playerInv, Inventory inv) {
        this(syncId, playerInv, inv, getBlockPosFromInventory(inv));
    }

    // Common private constructor
    private PrintingPressScreenHandler(int syncId, PlayerInventory playerInv, BlockPos pos) {
        this(syncId, playerInv, getBlockEntityInventory(playerInv.player.getWorld(), pos), pos);
    }

    // Base constructor
    private PrintingPressScreenHandler(int syncId, PlayerInventory playerInv, Inventory inv, BlockPos pos) {
        super(ModScreenHandlers.PRINTING_PRESS, syncId);
        this.inventory = inv;
        this.pos = pos;

        // Machine slots
        // 0 Draft slot - only accepts DRAFT items
        this.addSlot(new Slot(inv, 0, 32, 24) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(akru.modid.registry.ModItems.DRAFT);
            }
        });

        // 1 Paper slot - only accepts PAPER
        this.addSlot(new Slot(inv, 1, 64, 24) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(net.minecraft.item.Items.PAPER);
            }
        });

        // 2 Binding slot - only accepts LEATHER (book) or STRING (newspaper)
        this.addSlot(new Slot(inv, 2, 32, 56) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(net.minecraft.item.Items.LEATHER) || 
                       stack.isOf(net.minecraft.item.Items.STRING);
            }
        });

        // 3 Ink slot - only accepts INK_SAC
        this.addSlot(new Slot(inv, 3, 64, 56) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(net.minecraft.item.Items.INK_SAC);
            }
        });

        // 4 Output (use furnace output position)
        this.addSlot(new Slot(inv, 4, 160, 40) {
            @Override public boolean canInsert(ItemStack stack) { return false; }
        });

        // Player inventory
        int startX = 32;
        int startY = 94;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, 9 + col + row * 9, startX + col * 18, startY + row * 18));
            }
        }

        // Hotbar
        int hotbarY = 150;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, startX + col * 18, hotbarY));
        }

        if (inv instanceof PressInventoryAdapter adapter) {
            this.propertyDelegate = adapter.getBlockEntity().getProperties();
            this.addProperties(this.propertyDelegate);
        }
    }

    private static BlockPos getBlockPosFromInventory(Inventory inv) {
        if (inv instanceof PressInventoryAdapter adapter) {
            return adapter.getBlockEntity().getPos();
        }
        return BlockPos.ORIGIN; // fallback
    }

    private static Inventory getBlockEntityInventory(World world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof PrintingPressBlockEntity be) {
            // We'll upgrade to a proper Inventory implementation next,
            // but for now we can adapt by wrapping later.
            return new PressInventoryAdapter(be);
        }
        // Fallback so client doesn't crash if something goes wrong
        return new net.minecraft.inventory.SimpleInventory(5);
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return true; // tighten later using distance check
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        ItemStack newStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasStack()) {
            ItemStack original = slot.getStack();
            newStack = original.copy();

            int machineSlots = 5;
            if (index < machineSlots) {
                if (!this.insertItem(original, machineSlots, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!this.insertItem(original, 0, machineSlots - 1, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (original.isEmpty()) slot.setStack(ItemStack.EMPTY);
            else slot.markDirty();
        }
        return newStack;
    }

    public int getProgress() {
        return propertyDelegate != null ? propertyDelegate.get(0) : 0;
    }
    
    public int getMaxProgress() {
        return propertyDelegate != null ? Math.max(1, propertyDelegate.get(1)) : 1;
    }
}