package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** MoveGoodsAction：battle 线程内执行 goods/recovery 业务。 */
public class MoveGoodsAction implements Consumer<BattleSession> {

    private final BattleGoodsService owner;

    private final long userId;

    private final int fromPos;

    private final int toPos;

    public MoveGoodsAction(BattleGoodsService owner, long userId, int fromPos, int toPos) {
        this.owner = owner;
        this.userId = userId;
        this.fromPos = fromPos;
        this.toPos = toPos;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runMoveGoods(session, userId, fromPos, toPos);
    }
}
