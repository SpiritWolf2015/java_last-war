package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Predicate;

/** 写操作入队判定：委托 BattleSession 的门禁方法。 */
public class EnqueueWritePredicate implements Predicate<BattleCommand> {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    public EnqueueWritePredicate(BattleSession owner) {
        this.owner = owner;
    }

    @Override
    public boolean test(BattleCommand command) {
        return owner.enqueueWriteIfNeeded(command);
    }
}
