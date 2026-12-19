package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_EnemyHeroAttackFriendHero(80021)`：
 * 若“攻击过友方英雄（3 秒内）的敌方英雄”进入观察半径，则返回成功。
 */
public class RobotEnemyHeroAttackFriendHeroCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;
    private final int radiusFactor;

    public RobotEnemyHeroAttackFriendHeroCondition(String name, int radiusFactor, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
        this.radiusFactor = Math.max(0, radiusFactor);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup session = gameUnitQueryService.getUnitSpace(unit);
        if (session == null || unit == null || unit.isDead() || !gameUnitQueryService.isHero(unit)) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(gameUnitQueryService.getIdentity(unit), unit);
        double watchRadius = radiusFactor * 100.0;
        double watchR2 = watchRadius * watchRadius;
        double scanRadius = watchRadius + 1000.0;
        double scanR2 = scanRadius * scanRadius;

        Set<Long> enemyHeroAttackers = new HashSet<>();

        for (GameUnit around : session.getAllUnits()) {
            if (around == null || around == unit || around.isDead()) {
                continue;
            }
            if (!gameUnitQueryService.isHero(around)) {
                continue;
            }
            if (campRelationService.isEnemy(unit.getCamp(), around.getCamp())) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, around) > scanR2) {
                continue;
            }
            enemyHeroAttackers.addAll(gameUnitQueryService.getBehaviorAccess(around)
                .getRecentHeroAttackerObjGuidsForRobotAi(around, RobotAiConsts.HURT_WINDOW_MS, now));
        }

        for (Long attackerGuid : enemyHeroAttackers) {
            if (attackerGuid <= 0) {
                continue;
            }
            GameUnit enemy = session.getUnit(attackerGuid);
            if (enemy == null || enemy.isDead() || !gameUnitQueryService.isHero(enemy)) {
                continue;
            }
            if (!campRelationService.isEnemy(unit.getCamp(), enemy.getCamp())) {
                continue;
            }
            if (RobotBtUtil.dist2(unit, enemy) <= watchR2) {
                return Result.SUCCESS;
            }
        }

        return Result.FAILURE;
    }
}
