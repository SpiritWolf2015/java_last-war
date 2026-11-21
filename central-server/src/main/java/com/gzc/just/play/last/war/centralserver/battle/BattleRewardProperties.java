package com.gzc.just.play.last.war.centralserver.battle;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Central 战斗结算奖励配置。
 * 当前先落到应用配置，后续可继续接到 `game_configs` 或运营配置中心。
 */
@ConfigurationProperties(prefix = "central.battle.reward")
public class BattleRewardProperties {

    private final Exp exp = new Exp();

    private final Gold gold = new Gold();

    public Exp getExp() {
        return exp;
    }

    public Gold getGold() {
        return gold;
    }
}
