package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeAct_Absorb(90009)`：吸附/捕获野怪。
 * <p>
 * C++ 逻辑要点：
 * - 必须锁定目标且目标为 WildNPC
 * - 根据当前吸附槽占用情况选择 remove slot（C++ 实现为“最后一个非空槽位，否则 0”）
 * - 发送 AskAbsorbMonster(absorbSlot)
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

        long now = System.currentTimeMillis();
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

        // 近似对齐 C++ IfWildNPC：目标为怪物阵营的 NPC
        if (target.getCamp() != GameObjectCamp.MONSTER) {
            return Result.FAILURE;
        }

        int absorbSlot = 0;
        // 对齐 C++：选择“最后一个非空槽位，否则 0”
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
