package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * BattleUserInfo的复合主键类
 * 由battleId和userId组成
 */
@Getter
@Setter
@EqualsAndHashCode
public class BattleUserInfoId implements InBattlePojo {

    private Long battleId;

    private Long userId;

    public BattleUserInfoId() {
    }

    public BattleUserInfoId(Long battleId, Long userId) {
        this.battleId = battleId;
        this.userId = userId;
    }
}
