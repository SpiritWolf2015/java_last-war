package com.gzc.just.play.last.war.centralserver.battle;

/** 战斗奖励。 */
public class BattleReward {
    final long expReward;

    final long goldReward;

    BattleReward(long expReward, long goldReward) {
        this.expReward = expReward;
        this.goldReward = goldReward;
    }
}
