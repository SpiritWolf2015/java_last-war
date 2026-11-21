package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** SellGoodsAction：battle 线程内执行 goods/recovery 业务。 */
public class SellGoodsAction implements Consumer<BattleSession> {

    private final BattleGoodsService owner;

    private final long userId;

    private final int goodsPos;

    public SellGoodsAction(BattleGoodsService owner, long userId, int goodsPos) {
        this.owner = owner;
        this.userId = userId;
        this.goodsPos = goodsPos;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runSellGoods(session, userId, goodsPos);
    }
}
