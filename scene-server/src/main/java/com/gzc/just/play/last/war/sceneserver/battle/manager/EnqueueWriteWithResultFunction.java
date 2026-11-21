package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Function;

/** 带返回值的写操作入队判定：委托 BattleSession 的门禁方法。 */
public class EnqueueWriteWithResultFunction implements Function<BattleCommand, Boolean> {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    public EnqueueWriteWithResultFunction(BattleSession owner) {
        this.owner = owner;
    }

    @Override
    public Boolean apply(BattleCommand command) {
        return owner.enqueueWriteIfNeededWithResult(command);
    }
}
