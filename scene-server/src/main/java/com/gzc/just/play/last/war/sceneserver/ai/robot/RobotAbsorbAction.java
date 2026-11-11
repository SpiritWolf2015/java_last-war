package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeAct_Absorb(90009)` 行为树动作节点。
 * <p>
 * C++ 判断条件：
 * - 检查目标是否为 WildNPC（阵营为 MONSTER）
 * - 检查英雄是否有可吸收的怪物（getAbsorbMonsterTypeId(slot) != 0）
 * - 发送 AskAbsorbMonster(absorbSlot)
 */
public class RobotAbsorbAction extends ActionNode {

    public RobotAbsorbAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup spaceSession = RobotBtUtil.sessionOf(unit);
        BattleMessageGateway messageSession = RobotBtUtil.sessionOf(unit);
        if (spaceSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        if (!(unit instanceof Hero hero)) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long locked = unit.getLockedTargetObjGuid();

        if (locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = spaceSession.getUnit(locked);
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++：野怪为 eGOCamp_AllEnemy(-1)（SSBattle_Scene.cpp:350）
        if (target.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return Result.FAILURE;
        }

        int absorbSlot = 0;
        // 对齐 C++：检查英雄是否有可吸收的怪物（getAbsorbMonsterTypeId(slot) != 0）
        if (hero.getAbsorbMonsterTypeId(0) != 0) {
            absorbSlot = 0;
        }
        if (hero.getAbsorbMonsterTypeId(1) != 0) {
            absorbSlot = 1;
        }

        GCToSS.Absorb msg = GCToSS.Absorb.newBuilder().setRemoveid(absorbSlot).build();
        messageSession.submitMessage(playerGuid,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE, msg.toByteArray());
        return Result.RUNNING;

    }
}
