package com.gzc.just.play.last.war.sceneserver.battle.goods;

/** GoodsUseResult（自 BattleGoodsRuleUtils 拆分出的顶层类型）。 */
public record GoodsUseResult(
    boolean success,
    int skillId,
    boolean goodsChanged,
    boolean heroChanged) {

    public static GoodsUseResult noop() {
        return new GoodsUseResult(false, 0, false, false);
    }

    public static GoodsUseResult changed(int skillId,
        boolean goodsChanged,
        boolean heroChanged) {
        return new GoodsUseResult(true, skillId, goodsChanged, heroChanged);
    }
}
