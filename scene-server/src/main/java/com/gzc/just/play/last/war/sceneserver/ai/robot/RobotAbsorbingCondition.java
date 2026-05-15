package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 瀵归綈 C++ `SSBTreeCon_Absorbing(80033)`锛氬垽鏂満鍣ㄤ汉褰撳墠鏄惁澶勪簬鈥滃惛闄勬墽琛屼腑鈥濈姸鎬併€?
 * <p>
 * 杩佺Щ涓棿鎬佽鏄庯細Java 渚у皻鏈嫭绔嬪缓妯?C++ 鐨?`IfAbsorbing()` 杩愯鎬佹爣璁帮紝褰撳墠鐢ㄢ€滄妧鑳芥€佽繍琛屼腑 + 閿佸畾鐩爣涓洪噹鎬€濊繎浼笺€?
 */
public class RobotAbsorbingCondition extends ConditionNode {

    public RobotAbsorbingCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        if (!hero.isInSkillSyncState()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, hero);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++：NPC 怪物属于 CAMP_3 阵营
        return target.getCamp() == GameObjectCamp.CAMP_3 ? Result.SUCCESS : Result.FAILURE;
    }
}
