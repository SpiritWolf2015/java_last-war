package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 瀵归綈 C++ `SSBTreeAct_Absorb(90009)`锛氬惛闄?鎹曡幏閲庢€€?
 * <p>
 * C++ 閫昏緫瑕佺偣锛?
 * - 蹇呴』閿佸畾鐩爣涓旂洰鏍囦负 WildNPC
 * - 鏍规嵁褰撳墠鍚搁檮妲藉崰鐢ㄦ儏鍐甸€夋嫨 remove slot锛圕++ 瀹炵幇涓衡€滄渶鍚庝竴涓潪绌烘Ы浣嶏紝鍚﹀垯 0鈥濓級
 * - 鍙戦€?AskAbsorbMonster(absorbSlot)
 */
public class RobotAbsorbAction extends ActionNode {

    private static final long ABSORB_COOLDOWN_MS = 450;

    private long lastAbsorbAt = 0;

    public RobotAbsorbAction(String name) {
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

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastAbsorbAt < ABSORB_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 杩戜技瀵归綈 C++ IfWildNPC锛氱洰鏍囦负鎬墿闃佃惀鐨?NPC
        if (target.getCamp() != GameObjectCamp.MONSTER) {
            return Result.FAILURE;
        }

        int absorbSlot = 0;
        // 瀵归綈 C++锛氶€夋嫨鈥滄渶鍚庝竴涓潪绌烘Ы浣嶏紝鍚﹀垯 0鈥?
        if (hero.getAbsorbMonsterTypeId(0) != 0) {
            absorbSlot = 0;
        }
        if (hero.getAbsorbMonsterTypeId(1) != 0) {
            absorbSlot = 1;
        }

        GCToSS.Absorb msg = GCToSS.Absorb.newBuilder().setRemoveid(absorbSlot).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE, msg.toByteArray());

        lastAbsorbAt = now;
        return Result.RUNNING;
    }
}

