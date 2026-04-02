package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeAct_BuyItem(90002)`锛氭寜鑻遍泟閰嶇疆鐨勮喘涔板簭鍒楄喘涔拌澶囥€?
 * <p>
 * C++ 閫昏緫锛?
 * - itemId = HeroCfg.aun32BuyItemList[AI.GetNextBuyItemIndex()]
 * - Hero.AskBuyGoods(itemId)
 * - AI.OnBoughtOneItem()锛堟棤璁烘垚鍔熷け璐ラ兘鎺ㄨ繘 index锛?
 */
public class RobotBuyItemAction extends ActionNode {

    private static final long BUY_COOLDOWN_MS = 450;

    public RobotBuyItemAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        if (!(unit instanceof Hero hero)) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - mem.getLastBuyAtMillis() < BUY_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        int[] buyList = UnitConfigManager.getInstance().getHeroBuyItemList(hero.getHeroTypeId());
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
        // C++ 绾﹀畾锛? 琛ㄧず鈥滆喘涔板簭鍒楃粨鏉?鏃犵墿鍝佲€?
        if (itemId <= 0) {
            return Result.FAILURE;
        }


        // 瀵归綈 C++锛氭帹杩?index 涓嶄緷璧栬喘涔版槸鍚︽垚鍔?
        mem.advanceBuyItemIndex();
        mem.setLastBuyAtMillis(now);

        GCToSS.BuyGoods msg = GCToSS.BuyGoods.newBuilder().setTypeid(itemId).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE, msg.toByteArray());
        return Result.RUNNING;
    }
}

