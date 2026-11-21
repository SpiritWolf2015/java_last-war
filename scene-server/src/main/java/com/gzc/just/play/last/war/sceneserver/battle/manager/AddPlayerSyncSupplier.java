package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Supplier;

/** 新增玩家同步动作：委托宿主调用成员服务。 */
public class AddPlayerSyncSupplier implements Supplier<Boolean> {

    /** 本场战斗根对象。 */
    private final BattleSession owner;

    /** 玩家 ID。 */
    private final long playerId;

    /** 玩家名。 */
    private final String playerName;

    public AddPlayerSyncSupplier(BattleSession owner, long playerId, String playerName) {
        this.owner = owner;
        this.playerId = playerId;
        this.playerName = playerName;
    }

    @Override
    public Boolean get() {
        return owner.runAddPlayerSync(playerId, playerName);
    }
}
