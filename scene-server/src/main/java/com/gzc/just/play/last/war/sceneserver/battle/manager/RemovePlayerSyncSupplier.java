package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Supplier;

/** 移除玩家同步动作：委托宿主调用成员服务。 */
public class RemovePlayerSyncSupplier implements Supplier<Boolean> {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    /** 玩家 ID。 */
    private final long playerId;

    public RemovePlayerSyncSupplier(BattleSession owner, long playerId) {
        this.owner = owner;
        this.playerId = playerId;
    }

    @Override
    public Boolean get() {
        return owner.runRemovePlayerSync(playerId);
    }
}
