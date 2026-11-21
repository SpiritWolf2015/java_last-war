package com.gzc.just.play.last.war.sceneserver.battle.goods;

/** GoodsUseBridge（自 BattleGoodsService 拆分出的顶层类型）。 */
@FunctionalInterface
public interface GoodsUseBridge {
    void useSkill(long userId, int skillId);
}
