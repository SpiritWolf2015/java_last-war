package com.gzc.just.play.last.war.sceneserver.battle.service;

import java.util.Comparator;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/** 按座位号升序排列玩家战斗信息，用于固定英雄入场方位。 */
public class BattleUserInfoPositionComparator implements Comparator<BattleUserInfo> {

    @Override
    public int compare(BattleUserInfo a, BattleUserInfo b) {
        return Integer.compare(a.getPosition(), b.getPosition());
    }
}
