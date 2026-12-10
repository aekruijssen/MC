package akru.modid.blockentity;

import akru.modid.registry.ModBlockEntities;
import akru.modid.screen.PressInventoryAdapter;
import akru.modid.screen.PrintingPressScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class PrintingPressBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory, SidedInventory {
    private String draftText = "";
    private int progress = 0;
    private static final int MAX_PROGRESS = 100; // 5 seconds @ 20tps


    private String getActiveDraftText() {
        ItemStack draftStack = items.get(0);
        if (!draftStack.isEmpty() && draftStack.isOf(akru.modid.registry.ModItems.DRAFT)) {
            var tag = draftStack.getNbt();
            if (tag != null && tag.contains("DraftText")) {
                return tag.getString("DraftText");
            }
        }
        return this.draftText; // fallback from Edit button on machine
    }

    // Slots: 0 draft, 1 paper, 2 binding, 3 ink, 4 output
    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(5, ItemStack.EMPTY);

    public PrintingPressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PRINTING_PRESS_BE, pos, state);
    }

    public DefaultedList<ItemStack> getItems() {
        return items;
    }

    @Override
    public Text getDisplayName() {
        return Text.translatable("block.printingpress.printing_press");
    }

    @Override
    public void writeScreenOpeningData(net.minecraft.server.network.ServerPlayerEntity player, PacketByteBuf buf) {
        buf.writeBlockPos(this.pos);
    }

    @Override
    public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
        return new PrintingPressScreenHandler(syncId, playerInventory, new PressInventoryAdapter(this));
    }

    @Override
    public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        Inventories.writeNbt(nbt, items);
        nbt.putString("DraftText", getActiveDraftText());
        nbt.putInt("Progress", progress);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        Inventories.readNbt(nbt, items);
        draftText = nbt.getString("DraftText");
        progress = nbt.getInt("Progress");
    }

    public String getDraftText() {
        return getActiveDraftText();
    }

    public void setDraftText(String text) {
        this.draftText = text == null ? "" : text;
        markDirty();
        if (world != null) {
            world.updateListeners(pos, getCachedState(), getCachedState(), 3);
        }
    }

    public void tick() {
        if (world == null || world.isClient) return;

        if (canPrintOne()) {
            progress++;
            if (progress >= MAX_PROGRESS) {
                printOne();
                progress = 0;
            }
            markDirty();
        } else {
            progress = 0;
        }
    }

    private boolean canPrintOne() {
    if (getActiveDraftText() == null || getActiveDraftText().isBlank()) return false;

    ItemStack paper = items.get(1);
    ItemStack binding = items.get(2);
    ItemStack ink = items.get(3);
    ItemStack out = items.get(4);

    if (paper.isEmpty()) return false;
    if (ink.isEmpty() || !ink.isOf(net.minecraft.item.Items.INK_SAC)) return false;

    ItemStack result = getResultStack(binding);
    if (result.isEmpty()) return false;

    // output fit check
    if (out.isEmpty()) return true;
    if (!ItemStack.canCombine(out, result)) return false;
    return out.getCount() + result.getCount() <= out.getMaxCount();
}

private void printOne() {
    ItemStack paper = items.get(1);
    ItemStack binding = items.get(2);
    ItemStack ink = items.get(3);

    ItemStack result = getResultStack(binding);

    // consume: 1 paper + 1 ink + optional binding
    paper.decrement(1);
    ink.decrement(1);

    if (!binding.isEmpty()) {
        if (binding.isOf(net.minecraft.item.Items.LEATHER) || binding.isOf(net.minecraft.item.Items.STRING)) {
            binding.decrement(1);
        }
    }

    ItemStack out = items.get(4);
    if (out.isEmpty()) {
        items.set(4, result);
    } else {
        out.increment(result.getCount());
    }

    markDirty();
    world.updateListeners(pos, getCachedState(), getCachedState(), 3);
}

    private ItemStack getResultStack(ItemStack binding) {
        // paper + leather => vanilla written book
        if (!binding.isEmpty() && binding.isOf(net.minecraft.item.Items.LEATHER)) {
            return makeWrittenBook();
        }

        // paper + string => newspaper item
        if (!binding.isEmpty() && binding.isOf(net.minecraft.item.Items.STRING)) {
            return makeReadablePaper(akru.modid.registry.ModItems.NEWSPAPER, "Newspaper");
        }

        // paper only => page item
        return makeReadablePaper(akru.modid.registry.ModItems.PAGE, "Page");
    }

    private static final int MAX_PAGE_CHARS = 900; // safe under vanilla limits

    private net.minecraft.nbt.NbtList makePagesNbt(String fullText) {
        net.minecraft.nbt.NbtList pages = new net.minecraft.nbt.NbtList();
        if (fullText == null) fullText = "";

        int i = 0;
        while (i < fullText.length()) {
            int end = Math.min(fullText.length(), i + MAX_PAGE_CHARS);
            String chunk = fullText.substring(i, end);

            String json = net.minecraft.text.Text.Serializer.toJson(net.minecraft.text.Text.literal(chunk));
            pages.add(net.minecraft.nbt.NbtString.of(json));

            i = end;
        }

        // ensure at least 1 page
        if (pages.isEmpty()) {
            pages.add(net.minecraft.nbt.NbtString.of(
                    net.minecraft.text.Text.Serializer.toJson(net.minecraft.text.Text.literal(""))
            ));
        }

        return pages;
    }

    private ItemStack makeWrittenBook() {
        String text = getActiveDraftText();

        ItemStack book = new ItemStack(net.minecraft.item.Items.WRITTEN_BOOK);
        net.minecraft.nbt.NbtCompound tag = book.getOrCreateNbt();
        tag.putString("title", "Printed Book");
        tag.putString("author", "Printing Press");
        tag.put("pages", makePagesNbt(text));

        return book;
    }

    private ItemStack makeReadablePaper(net.minecraft.item.Item item, String title) {
        String text = getActiveDraftText();

        ItemStack s = new ItemStack(item);
        NbtCompound tag = s.getOrCreateNbt();
        tag.putString("title", title);
        tag.putString("author", "Printing Press");
        tag.put("pages", makePagesNbt(text));
        
        // keep the raw text too (for scrollable page item)
        tag.putString("DraftText", text);

        return s;
    }

    private final PropertyDelegate properties = new PropertyDelegate() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> progress;
                case 1 -> MAX_PROGRESS;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) progress = value;
        }
        @Override public int size() { return 2; }
    };

    public PropertyDelegate getProperties() {
        return properties;
    }

    // ========== INVENTORY INTERFACE METHODS ==========
    
    @Override
    public int size() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getStack(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        ItemStack result = Inventories.splitStack(items, slot, amount);
        if (!result.isEmpty()) {
            markDirty();
        }
        return result;
    }

    @Override
    public ItemStack removeStack(int slot) {
        return Inventories.removeStack(items, slot);
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (stack.getCount() > getMaxCountPerStack()) {
            stack.setCount(getMaxCountPerStack());
        }
        markDirty();
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        if (this.world.getBlockEntity(this.pos) != this) {
            return false;
        }
        return player.squaredDistanceTo((double)this.pos.getX() + 0.5, 
                                        (double)this.pos.getY() + 0.5, 
                                        (double)this.pos.getZ() + 0.5) <= 64.0;
    }

    @Override
    public void clear() {
        items.clear();
    }

    // ========== SIDED INVENTORY METHODS ==========

    private static final int[] TOP_SLOTS = {0, 1, 2, 3}; // All inputs from top (for hoppers)
    private static final int[] SIDE_SLOTS = {2, 3}; // Binding and Ink from sides (for Create/other mods)
    private static final int[] BOTTOM_SLOTS = {4}; // Output from bottom

    @Override
    public int[] getAvailableSlots(Direction side) {
        if (side == Direction.DOWN) {
            return BOTTOM_SLOTS; // Output only
        } else if (side == Direction.UP) {
            return TOP_SLOTS; // All input slots accessible from top
        } else {
            return SIDE_SLOTS; // Binding and Ink from sides (for automation mods)
        }
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack, Direction dir) {
        // Can't insert into output slot
        if (slot == 4) return false;
        
        // Check item type matches slot
        switch (slot) {
            case 0: // Draft slot
                return stack.isOf(akru.modid.registry.ModItems.DRAFT);
            case 1: // Paper slot
                return stack.isOf(net.minecraft.item.Items.PAPER);
            case 2: // Binding slot
                return stack.isOf(net.minecraft.item.Items.LEATHER) || 
                       stack.isOf(net.minecraft.item.Items.STRING);
            case 3: // Ink slot
                return stack.isOf(net.minecraft.item.Items.INK_SAC);
            default:
                return false;
        }
    }

    @Override
    public boolean canExtract(int slot, ItemStack stack, Direction dir) {
        // Only output slot (4) can be extracted from bottom
        return slot == 4 && dir == Direction.DOWN;
    }
}