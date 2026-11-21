package com.gzc.just.play.last.war.centralserver.inventory;

import java.util.List;
import java.util.function.Supplier;

import com.gzc.just.play.last.war.centralserver.inventory.model.ItemStack;

/** 查询玩家物品异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class GetPlayerItemsSupplier implements Supplier<List<ItemStack>> {

    private final InventoryManager host;

    private final Long playerId;

    /** 构造任务。 */
    public GetPlayerItemsSupplier(InventoryManager host, Long playerId) {
        this.host = host;
        this.playerId = playerId;
    }

    @Override
    public List<ItemStack> get() {
        return host.computeGetPlayerItems(playerId);
    }
}
