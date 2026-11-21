package com.gzc.just.play.last.war.sceneserver.battle.goods;

/** GoodsMutationResult（自 BattleGoodsRuleUtils 拆分出的顶层类型）。 */
public record GoodsMutationResult(
    boolean success,
    boolean cpChanged,
    boolean goodsChanged,
    boolean heroChanged) {

    public static GoodsMutationResult noop() {
        return new GoodsMutationResult(false, false, false, false);
    }

    public static GoodsMutationResult changed(boolean cpChanged,
        boolean goodsChanged,
        boolean heroChanged) {
        return new GoodsMutationResult(true, cpChanged, goodsChanged, heroChanged);
    }
}
