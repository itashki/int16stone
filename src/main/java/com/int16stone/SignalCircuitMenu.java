package com.int16stone;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Signal Circuit menu without slots: it holds the position and pushes live values to its viewer; edits arrive as a {@link CircuitEditPayload}. */
public class SignalCircuitMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    private final ContainerLevelAccess access;
    private final Player player;
    /** Client side: the last live values received (see {@link CircuitLivePayload}); null until the first. */
    public int[] liveIds, liveOutputs, liveInputs;
    private CircuitLivePayload sent;
    /** Client side: the server's design, null until the first {@link CircuitDesignPayload}. */
    public net.minecraft.nbt.CompoundTag design;
    /** Server side: the {@link SignalCircuitBlockEntity#designRevision} this viewer last got or authored. */
    public int sentRevision = -1;

    public SignalCircuitMenu(int id, ContainerLevelAccess access, BlockPos pos, Player player) {
        super(Int16stone.SIGNAL_CIRCUIT_MENU.get(), id);
        this.access = access;
        this.pos = pos;
        this.player = player;
    }

    /** Called every tick by the server player: sends the live values when they changed. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!(player instanceof ServerPlayer sp)) return;
        access.evaluate((level, p) -> level.getBlockEntity(p) instanceof SignalCircuitBlockEntity be ? be : null).ifPresent(be -> {
            if (sentRevision != be.designRevision()) {
                sentRevision = be.designRevision();
                PacketDistributor.sendToPlayer(sp, new CircuitDesignPayload(containerId, SignalCircuitBlockEntity.write(be.circuit())));
            }
            var nodes = be.circuit().nodes;
            int[] ids = new int[nodes.size()], outs = new int[nodes.size()], in = new int[96];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = nodes.get(i).id;
                outs[i] = nodes.get(i).output;
            }
            for (int s = 0; s < 6; s++) System.arraycopy(be.liveInputs()[s], 0, in, s * 16, 16);
            if (sent != null && Arrays.equals(sent.ids(), ids) && Arrays.equals(sent.outputs(), outs) && Arrays.equals(sent.inputs(), in)) return;
            sent = new CircuitLivePayload(containerId, ids, outs, in);
            PacketDistributor.sendToPlayer(sp, sent);
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Int16stone.SIGNAL_CIRCUIT.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
