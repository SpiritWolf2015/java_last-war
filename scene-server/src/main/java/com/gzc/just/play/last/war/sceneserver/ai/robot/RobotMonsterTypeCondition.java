package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_MonsterType(80042)`：
 * 锁定目标必须是野怪（非祭坛归属），并匹配怪物体型。
 * <pre>
 * parameters[0]：1=small，2=big
 * </pre>
 */
public class RobotMonsterTypeCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;
    private final int monsterType;

    public RobotMonsterTypeCondition(String name, int monsterType, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
        this.monsterType = monsterType;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = unit.getBattleSession();
        if (session == null || unit == null || unit.isDead()) {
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

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC npc) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327 / SSBTreeCon_MonsterType.cpp:20）：Java 以野怪阵营标记近似 NPC 分类
        if (target.getCamp() != GameObjectCamp.ALL_ENEMY || npc.getBelongAltar() > 0) {
            return Result.FAILURE;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(target, unit)) {
            return Result.FAILURE;
        }

        UnitConfig cfg = RobotBtUtil.unitConfigOf(unit, configLookup).getNpcConfigByTypeId(npc.getNpcTypeId());
        if (cfg == null) {
            return Result.FAILURE;
        }

        int child = cfg.npcCateChild;
        boolean matched = (monsterType == 1 && child == RobotAiConsts.NPC_CHILD_PER_SMALL)
            || (monsterType == 2 && child == RobotAiConsts.NPC_CHILD_PER_BIG);
        return matched ? Result.SUCCESS : Result.FAILURE;
    }
}
