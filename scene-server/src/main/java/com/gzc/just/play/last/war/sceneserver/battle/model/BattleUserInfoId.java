package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.io.Serializable;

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
public class BattleUserInfoId implements InBattlePojo, Serializable {

    private static final long serialVersionUID = 1L;

    private Long battleId;

    private Long userId;

    public BattleUserInfoId() {
    }

    public BattleUserInfoId(Long battleId, Long userId) {
        this.battleId = battleId;
        this.userId = userId;
    }
}
