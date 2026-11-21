package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** UseGoodsAction：battle 线程内执行 goods/recovery 业务。 */
public class UseGoodsAction implements Consumer<BattleSession> {

    private final BattleGoodsService owner;

    private final long userId;

    private final int goodsPos;

    private final GoodsUseBridge goodsUseBridge;

    public UseGoodsAction(BattleGoodsService owner, long userId, int goodsPos, GoodsUseBridge goodsUseBridge) {
        this.owner = owner;
        this.userId = userId;
        this.goodsPos = goodsPos;
        this.goodsUseBridge = goodsUseBridge;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runUseGoods(session, userId, goodsPos, goodsUseBridge);
    }
}
