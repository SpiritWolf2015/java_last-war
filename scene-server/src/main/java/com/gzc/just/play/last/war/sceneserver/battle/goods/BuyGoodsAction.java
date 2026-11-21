package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** BuyGoodsAction：battle 线程内执行 goods/recovery 业务。 */
public class BuyGoodsAction implements Consumer<BattleSession> {

    private final BattleGoodsService owner;

    private final long userId;

    private final int typeId;

    public BuyGoodsAction(BattleGoodsService owner, long userId, int typeId) {
        this.owner = owner;
        this.userId = userId;
        this.typeId = typeId;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runBuyGoods(session, userId, typeId);
    }
}
