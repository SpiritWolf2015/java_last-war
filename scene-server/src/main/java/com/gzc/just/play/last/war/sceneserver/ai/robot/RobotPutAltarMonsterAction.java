package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeAct_PutAltarMonster(90008)`：向锁定祭坛投放已吸附怪物。
 * <p>
 * C++ 语义要点：
 * - 从吸附槽位中取第一个非空怪物类型；
 * - 读取当前锁定目标作为祭坛；
 * - 发起 ReportAltarStrawSolder(altarId, monsterTypeId)。
 */
public class RobotPutAltarMonsterAction extends ActionNode {

    private static final long PUT_ALTAR_COOLDOWN_MS = 450;

    private long lastPutAt = 0;

    public RobotPutAltarMonsterAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, hero);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();
        if (now - lastPutAt < PUT_ALTAR_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        int monsterTypeId = 0;
        for (int i = 0; i < 2; i++) {
            int t = hero.getAbsorbMonsterTypeId(i);
            if (t > 0) {
                monsterTypeId = t;
                break;
            }
        }
        if (monsterTypeId <= 0) {
            return Result.FAILURE;
        }

        Long lockedTarget = session.getLockedTarget(playerGuid);
        if (lockedTarget == null || lockedTarget <= 0 || lockedTarget > Integer.MAX_VALUE) {
            return Result.FAILURE;
        }

        int altarId = lockedTarget.intValue();
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
                .setIndex(altarId)
                .setType(monsterTypeId)
                .build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE, msg.toByteArray());

        lastPutAt = now;
        return Result.RUNNING;
    }
}
