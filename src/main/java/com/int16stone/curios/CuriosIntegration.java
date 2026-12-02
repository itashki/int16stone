package com.int16stone.curios;

import com.int16stone.Int16stone;
import net.minecraft.world.entity.player.Player;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * The only class that imports Curios; call it only when {@code curios} is loaded. The Portable Signal Reader goes in a
 * charm slot (tag {@code curios:charm}, slot given to players by {@code data/int16stone/curios/entities/}) and reads
 * from there as from a hand.
 */
public final class CuriosIntegration {
    private CuriosIntegration() {}

    public static boolean wearsReader(Player player) {
        return CuriosApi.getCuriosInventory(player).map(inv -> inv.isEquipped(Int16stone.PORTABLE_READER.get())).orElse(false);
    }
}
