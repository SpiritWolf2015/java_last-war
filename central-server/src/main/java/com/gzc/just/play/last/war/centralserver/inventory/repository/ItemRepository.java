package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.inventory.model.Item;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface ItemRepository extends CrudRepository<Item, Long> {

    Optional<Item> findByName(String name);

    List<Item> findByType(String type);

    List<Item> findStackableItems();

    List<Item> findUsableItems();
}
