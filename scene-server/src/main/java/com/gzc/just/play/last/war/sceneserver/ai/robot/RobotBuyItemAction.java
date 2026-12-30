package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeAct_BuyItem(90002)`：按英雄配置的购买序列购买装备。
 * <p>
 * C++ 逻辑：
 * - itemId = HeroCfg.aun32BuyItemList[AI.GetNextBuyItemIndex()]
 * - Hero.AskBuyGoods(itemId)
 * - AI.OnBoughtOneItem()（无论成功失败都推进 index）
 */
public class RobotBuyItemAction extends ActionNode {

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;

    public RobotBuyItemAction(String name, BattleAiNodeDeps deps) {

        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleMessageGateway session = unit.getBattleSession();
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        if (!(unit instanceof Hero hero)) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Memory mem = RobotBtUtil.memoryOf(unit);
        if (mem == null) {
            return Result.FAILURE;
        }

        int[] buyList = RobotBtUtil.unitConfigOf(unit, configLookup).getHeroBuyItemList(hero.getHeroTypeId());

        if (buyList == null || buyList.length == 0) {
            return Result.FAILURE;
        }

        int idx = mem.getNextBuyItemIndex();
        if (idx < 0) {
            idx = 0;
        }
        if (idx >= buyList.length) {
            return Result.FAILURE;
        }

        int itemId = buyList[idx];
        // C++ 约定：0 表示“购买序列结束/无物品”
        if (itemId <= 0) {
            return Result.FAILURE;
        }

        // 对齐 C++：推进 index 不依赖购买是否成功
        mem.advanceBuyItemIndex();
        mem.setLastBuyAtMillis(RobotBtUtil.nowMillis(unit.getBattleSession(), unit));

        GCToSS.BuyGoods msg = GCToSS.BuyGoods.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods)
            .setTypeid(itemId)
            .build();

        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE, msg.toByteArray());
        return Result.RUNNING;
    }
}
