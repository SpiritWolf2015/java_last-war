package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.function.Supplier;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗世界全部单位的供应器，替代 this::getAllUnits 方法引用，符合 JVM 热更一文件一主体规范。
 */
public class AllUnitsSupplier implements Supplier<Collection<GameUnit>> {

    private final UnitRegistry registry;

    /** 构造供应器。 */
    public AllUnitsSupplier(UnitRegistry registry) {
        this.registry = registry;
    }

    @Override
    public Collection<GameUnit> get() {
        return registry.getAllUnits();
    }
}
