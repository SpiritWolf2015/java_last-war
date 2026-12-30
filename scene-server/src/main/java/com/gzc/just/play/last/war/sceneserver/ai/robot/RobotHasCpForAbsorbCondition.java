package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeCon_HasCpForAbsorb(80044)` 条件节点。
 * <p>
 * C++ 判断条件：
 * - 检查目标是否为 NPC 且阵营为 MONSTER
 * - 检查英雄是否有足够的 CP 吸收该 NPC（根据 NPCCfg.n32ConsumeCP）
 * <p>
 * Java 此处故意不读表，只检查英雄 CP 是否 >= 硬编码阈值（与 C++ 行为一致）。
 */
public class RobotHasCpForAbsorbCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    public RobotHasCpForAbsorbCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = unit.getBattleSession();
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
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
        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (!(target instanceof NPC npc) || target.isDead() || target.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return Result.FAILURE;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(target, hero)) {
            return Result.FAILURE;
        }

        int needCp = RobotBtUtil.unitConfigOf(unit, configLookup).getNpcAbsorbCost(npc);
        if (needCp < 0) {
            return Result.FAILURE;
        }
        return hero.getPersonalCp() >= needCp ? Result.SUCCESS : Result.FAILURE;

    }
}
