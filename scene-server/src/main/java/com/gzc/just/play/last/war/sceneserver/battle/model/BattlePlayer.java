package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗参与者信息。
 */
@Getter
@Setter
public class BattlePlayer implements InBattlePojo {
    private final long playerId;

    private final String playerName;

    private final long joinTime;

    private boolean ready = false;

    public BattlePlayer(long playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.joinTime = System.currentTimeMillis();
    }
}
