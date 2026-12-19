package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_FriendHeroHurted(80020)`：
 * 半径内存在“最近 3 秒被英雄伤害过”的友方英雄，则锁定该敌方英雄并返回成功。
 */
public class RobotFriendHeroHurtedCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final CampRelationService campRelationService;
    private final int radiusFactor;

    public RobotFriendHeroHurtedCondition(String name, int radiusFactor, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.gameUnitWriteDao = deps.getGameUnitWriteDao();
        this.campRelationService = deps.getCampRelationService();
        this.radiusFactor = Math.max(0, radiusFactor);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup session = gameUnitQueryService.getUnitSpace(unit);
        if (session == null || unit == null || unit.isDead() || !gameUnitQueryService.isHero(unit)) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(gameUnitQueryService.getIdentity(unit), unit);
        double radius = radiusFactor * 100.0;
        double r2 = radius * radius;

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
            if (RobotBtUtil.dist2(unit, around) > r2) {
                continue;
            }

            Set<Long> heroAttackers = gameUnitQueryService.getBehaviorAccess(around)
            .getRecentHeroAttackerObjGuidsForRobotAi(around, RobotAiConsts.HURT_WINDOW_MS, now);
            for (Long attackerGuid : heroAttackers) {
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
                gameUnitWriteDao.setLockedTargetObjGuid(unit, enemy.getObjectId());
                return Result.SUCCESS;
            }
        }
        return Result.FAILURE;
    }
}
