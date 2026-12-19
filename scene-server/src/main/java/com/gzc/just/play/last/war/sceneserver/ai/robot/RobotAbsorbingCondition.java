package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_Absorbing(80033)`：判断机器人当前是否处于“吸附执行中”状态。
 * <p>
 * 迁移中间态说明：Java 侧尚未独立建模 C++ 的 `IfAbsorbing()` 运行态标记，当前用“技能态运行中 + 锁定目标为野怪”近似。
 */
public class RobotAbsorbingCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    public RobotAbsorbingCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = gameUnitQueryService.getUnitLookup(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        if (!gameUnitQueryService.isInSkillSyncState(hero)) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(hero);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long locked = unit.getLockedTargetObjGuid();
        if (locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (target.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return Result.FAILURE;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        return campRelationService.isEnemy(target, hero) ? Result.SUCCESS : Result.FAILURE;
    }
}
