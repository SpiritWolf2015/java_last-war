package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasSelfAltar(80028)`：
 * 在一定半径内寻找己方祭坛建筑并锁定目标。
 * <pre>
 * parameters[0]：半径系数（C++ 语义：*100）
 * parameters[1]：祭坛状态过滤（1=祭坛无怪，2=祭坛有怪，其他=不过滤）
 * </pre>
 */
public class RobotHasSelfAltarCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final CampRelationService campRelationService;

    private final NpcAccess npcService;

    private final int radiusFactor;

    private final int altarStateFilter;

    public RobotHasSelfAltarCondition(String name, int radiusFactor, int altarStateFilter, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.gameUnitWriteDao = deps.getGameUnitWriteDao();
        this.campRelationService = deps.getCampRelationService();
        this.npcService = deps.getNpcService();
        this.radiusFactor = radiusFactor;
        this.altarStateFilter = altarStateFilter;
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

        double r = radiusFactor > 0 ? radiusFactor * 100.0 : 60.0;
        double r2 = r * r;

        GameUnit best = null;
        double bestD2 = Double.MAX_VALUE;

        for (GameUnit other : session.getAllUnits()) {
            if (!(other instanceof NPC npc) || other == unit || other.isDead()) {
                continue;
            }
            if (campRelationService.isEnemy(unit.getCamp(), other.getCamp())) {
                continue;
            }
            if (!isAltarBuilding(npc, configLookup)) {
                continue;
            }

            boolean hasMonster = npcService.hasHoldNpcState(npc);
            if (altarStateFilter == 1 && hasMonster) {
                continue;
            }
            if (altarStateFilter == 2 && !hasMonster) {
                continue;
            }

            double d2 = RobotBtUtil.dist2(unit, other);
            if (d2 > r2) {
                continue;
            }
            if (d2 < bestD2) {
                bestD2 = d2;
                best = other;
            }
        }

        if (best == null) {
            return Result.FAILURE;
        }

        gameUnitWriteDao.setLockedTargetObjGuid(unit, best.getObjectId());
        return Result.SUCCESS;
    }

    private static boolean isAltarBuilding(NPC npc, BattleConfigLookup fallback) {
        if (npc == null) {
            return false;
        }
        UnitConfig cfg = RobotBtUtil.unitConfigOf(npc, fallback).getNpcConfigByTypeId(npc.getNpcTypeId());
        return cfg != null && cfg.npcCate == 3 && cfg.npcCateChild == 10;
    }
}
