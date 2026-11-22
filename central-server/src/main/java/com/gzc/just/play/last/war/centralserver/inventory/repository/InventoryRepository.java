package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.inventory.model.Inventory;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface InventoryRepository extends CrudRepository<Inventory, Long> {

    Optional<Inventory> findByPlayerId(Long playerId);
}
