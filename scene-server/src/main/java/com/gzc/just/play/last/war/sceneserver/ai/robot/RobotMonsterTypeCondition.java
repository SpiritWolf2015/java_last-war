package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 瀵归綈 C++ `SSBTreeCon_MonsterType(80042)`锛?
 * 閿佸畾鐩爣蹇呴』鏄噹鎬紙闈炵キ鍧涘綊灞烇級锛屽苟鍖归厤鎬墿浣撳瀷銆?
 * <pre>
 * parameters[0]锛?=small锛?=big
 * </pre>
 */
public class RobotMonsterTypeCondition extends ConditionNode {

    private static final int NPC_CHILD_PER_SMALL = 3;
    private static final int NPC_CHILD_PER_BIG = 4;

    private final int monsterType;

    public RobotMonsterTypeCondition(String name, int monsterType) {
        super(name);
        this.monsterType = monsterType;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC npc) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++：NPC 怪物属于 CAMP_3 阵营
        if (target.getCamp() != GameObjectCamp.CAMP_3 || npc.getBelongAltar() > 0) {
            return Result.FAILURE;
        }

        UnitConfigManager.UnitConfig cfg = UnitConfigManager.getInstance().getNpcConfigByTypeId(npc.getNpcTypeId());
        if (cfg == null) {
            return Result.FAILURE;
        }

        int child = cfg.npcCateChild;
        boolean matched = (monsterType == 1 && child == NPC_CHILD_PER_SMALL)
                || (monsterType == 2 && child == NPC_CHILD_PER_BIG);
        return matched ? Result.SUCCESS : Result.FAILURE;
    }
}
