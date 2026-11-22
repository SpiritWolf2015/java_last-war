package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.List;

import com.gzc.just.play.last.war.centralserver.inventory.model.ItemStack;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface ItemStackRepository extends CrudRepository<ItemStack, Long> {

    List<ItemStack> findByInventoryId(Long inventoryId);

    List<ItemStack> findByInventoryIdAndItemId(Long inventoryId, Long itemId);

    Integer sumQuantitiesByInventoryId( Long inventoryId);

    Integer sumQuantitiesByInventoryIdAndItemId( Long inventoryId,  Long itemId);
}
