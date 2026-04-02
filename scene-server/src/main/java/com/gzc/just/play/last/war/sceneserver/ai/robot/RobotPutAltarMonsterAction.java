package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeAct_PutAltarMonster(90008)`锛氬悜閿佸畾绁潧鎶曟斁宸插惛闄勬€墿銆?
 * <p>
 * C++ 璇箟瑕佺偣锛?
 * - 浠庡惛闄勬Ы浣嶄腑鍙栫涓€涓潪绌烘€墿绫诲瀷锛?
 * - 璇诲彇褰撳墠閿佸畾鐩爣浣滀负绁潧锛?
 * - 鍙戣捣 ReportAltarStrawSolder(altarId, monsterTypeId)銆?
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

        long now = RobotBtUtil.nowMillis(session, unit);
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

