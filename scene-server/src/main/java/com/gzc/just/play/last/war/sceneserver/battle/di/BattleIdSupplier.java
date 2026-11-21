package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongSupplier;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * battleId 延迟供应器，替代 session::getBattleId 方法引用，符合 JVM 热更一文件一主体规范。
 */
public class BattleIdSupplier implements LongSupplier {

    private final BattleSession session;

    /** 构造供应器。 */
    public BattleIdSupplier(BattleSession session) {
        this.session = session;
    }

    @Override
    public long getAsLong() {
        return session.getBattleId();
    }
}
