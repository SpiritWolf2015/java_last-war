package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongSupplier;

/**
 * battleId 延迟供应器，替代方法引用，符合 JVM 热更一文件一主体规范。
 *
 * <p>依赖 {@link BattleSeed} 而非战斗根对象：本类是装配期的叶子对象，
 * SHALL NOT 反向持有 {@code BattleSession}。否则编译期对象图会形成
 * 「根对象 → UnitRegistry → 本供应器 → 根对象」的循环依赖，
 * 阶段 A 的编译期零环验证将失败。
 */
public class BattleIdSupplier implements LongSupplier {

    private final BattleSeed seed;

    /** 构造供应器。 */
    public BattleIdSupplier(BattleSeed seed) {
        this.seed = seed;
    }

    @Override
    public long getAsLong() {
        return seed.getBattleId();
    }
}
