package com.int16stone;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A plate that holds one Punch Card: the Punch Card Reader and Writer. The card sits in {@link #card}; the menu's slot
 * and {@link #items} (hoppers, funnels: any side) reach it, and it drops when the block goes. Automation puts a card in
 * only when the device is empty and takes it out only once {@link #released()}. Clients get whether there is a card
 * and its colour, never its signals.
 */
public abstract class CardDeviceBlockEntity extends BlockEntity implements MenuProvider, PostHost {
    protected ItemStack card = ItemStack.EMPTY;
    protected final List<WireEnd> ends;
    private int color = -1; // the card's colour on clients, -1 without a card

    protected CardDeviceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int posts) {
        super(type, pos, state);
        ends = WireEnd.create(this, posts);
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        setChanged();
    }

    /** What pin {@code port} reads now: the most over its channels. */
    protected int pin(int port) {
        return SignalNetwork.max(pins(port));
    }

    /** What post {@code port} reads now on each channel (shared: read it only). */
    protected int[] pins(int port) {
        WireEnd e = ends.get(port);
        e.refresh(false);
        return e.signals();
    }

    /** Signals to a step of the card in it. */
    protected int width() {
        return PunchCardItem.width(card);
    }

    @Override
    public void serverTick() {
        PostHost.super.serverTick();
        // a printed or /data-merged device may show a card it does not hold, or hide one it does
        BlockState state = getBlockState();
        if (state.getValue(CardDeviceBlock.CARD) == card.isEmpty()) level.setBlock(worldPosition, state.setValue(CardDeviceBlock.CARD, !card.isEmpty()), Block.UPDATE_ALL);
    }

    /** A new card went in, or the card came out ({@link #card} is already the new one). */
    protected abstract void cardChanged();

    /** Puts what the device keeps of the card onto it, before the card leaves. */
    protected void bake() {
    }

    /** A copy of the card as {@link #bake()} would leave it, without changing the device. */
    protected ItemStack baked() {
        return card.copy();
    }

    /** Whether automation may take the card out now: the device is done with it. */
    protected abstract boolean released();

    /** The card slot for hoppers and other automation, on every side. */
    public final IItemHandler items = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return card;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !card.isEmpty() || !isItemValid(slot, stack)) return stack;
            if (!simulate) setCard(stack.copyWithCount(1));
            return stack.copyWithCount(stack.getCount() - 1);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || card.isEmpty() || !released()) return ItemStack.EMPTY;
            return simulate ? baked() : takeCard();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof PunchCardItem;
        }
    };

    /** Whether a player may take the card out now. */
    public boolean cardLocked() {
        return false;
    }

    /** The translation key of post {@code port}'s name, for the portable reader's labels. */
    public abstract String portKey(int port);

    /** What post {@code port} carries now, for the portable reader's labels. */
    public int reading(int port) {
        return SignalNetwork.max(ends.get(port).networkSignals());
    }

    public ItemStack takeCard() {
        bake();
        ItemStack out = card;
        setCard(ItemStack.EMPTY);
        return out;
    }

    /** The card, out of a device that is going: no block update, since the block is already gone. */
    public ItemStack dropCard() {
        bake();
        ItemStack out = card;
        card = ItemStack.EMPTY;
        cardChanged();
        return out;
    }

    public void setCard(ItemStack stack) {
        card = stack;
        cardChanged();
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            boolean has = !card.isEmpty();
            if (state.getValue(CardDeviceBlock.CARD) != has) level.setBlock(worldPosition, state.setValue(CardDeviceBlock.CARD, has), Block.UPDATE_ALL);
            else level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** The colour an inserted card is drawn in. */
    public int color() {
        return color < 0 ? PunchCardItem.BLANK : color;
    }

    /** The menu's view of the card slot. */
    public Container slot() {
        return new Container() {
            @Override
            public int getContainerSize() {
                return 1;
            }

            @Override
            public boolean isEmpty() {
                return card.isEmpty();
            }

            @Override
            public ItemStack getItem(int i) {
                return card;
            }

            @Override
            public ItemStack removeItem(int i, int count) {
                return count <= 0 || card.isEmpty() ? ItemStack.EMPTY : takeCard();
            }

            @Override
            public ItemStack removeItemNoUpdate(int i) {
                return takeCard();
            }

            @Override
            public void setItem(int i, ItemStack stack) {
                if (stack != card) setCard(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public boolean canPlaceItem(int i, ItemStack stack) {
                return stack.getItem() instanceof PunchCardItem;
            }

            @Override
            public void setChanged() {
                CardDeviceBlockEntity.this.setChanged();
            }

            @Override
            public boolean stillValid(Player player) {
                return !isRemoved() && player.canInteractWithBlock(worldPosition, 4);
            }

            @Override
            public void clearContent() {
                takeCard();
            }
        };
    }

    /** Menu data, see {@link CardDeviceMenu}. */
    protected abstract ContainerData data();

    /** A GUI button, see {@link CardDeviceMenu}. */
    protected abstract void button(int id);

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new CardDeviceMenu(id, inv, slot(), data(), ContainerLevelAccess.create(level, worldPosition), this instanceof CardReaderBlockEntity, this::button);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        ends.forEach(WireEnd::onLoad);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ends.forEach(WireEnd::onRemoved);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        WireEnd.saveAll(ends, tag);
        tag.putInt("color", card.isEmpty() ? -1 : PunchCardItem.color(card));
        writeClient(tag);
        return tag;
    }

    /** What else clients get. */
    protected void writeClient(CompoundTag tag) {
    }

    protected void readClient(CompoundTag tag) {
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadEnds(tag);
        readClient(tag);
        int c = tag.getInt("color");
        if (c == color) return;
        color = c;
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE); // redraw the card's tint
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        handleUpdateTag(pkt.getTag(), registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void loadEnds(CompoundTag tag) {
        var ports = tag.getList("ports", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ends.size(); i++) ends.get(i).load(i < ports.size() ? ports.getCompound(i) : new CompoundTag());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        bake();
        if (!card.isEmpty()) tag.put("card", card.save(registries));
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        card = tag.contains("card") ? ItemStack.parseOptional(registries, tag.getCompound("card")) : ItemStack.EMPTY;
        cardChanged();
        loadEnds(tag);
    }

    /** A schematic prints the device without its card (and what it was doing with it), or it would copy filled cards for free. */
    @Override
    public void writePrint(CompoundTag tag, HolderLookup.Provider registries) {
        PostHost.super.writePrint(tag, registries);
        tag.remove("card");
        tag.remove("state");
    }
}
