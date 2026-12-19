package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对齐 C++ `SSBTreeAct_Absorb(90009)` 行为树动作节点。
 * <p>
 * C++ 判断条件：
 * - 检查目标是否为 WildNPC（阵营为 MONSTER）
 * - 检查英雄是否有可吸收的怪物（getAbsorbMonsterTypeId(slot) != 0）
 * - 发送 AskAbsorbMonster(absorbSlot)
 */
public class RobotAbsorbAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    private final CampRelationService campRelationService;

    public RobotAbsorbAction(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.heroService = deps.getHeroService();
        this.campRelationService = deps.getCampRelationService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup spaceSession = gameUnitQueryService.getUnitSpace(unit);
        BattleMessageGateway messageSession = gameUnitQueryService.getMessageGateway(unit);
        if (spaceSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        if (!(unit instanceof Hero hero)) {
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

        GameUnit target = spaceSession.getUnit(locked);
        if (!(target instanceof NPC) || target.isDead()) {
            return Result.FAILURE;
        }

        // 对齐 C++ IfWildNPC()（SSAI_Hero.cpp:327）：Java 以野怪阵营标记近似 NPC 分类
        if (target.getCamp() != GameObjectCamp.ALL_ENEMY) {
            return Result.FAILURE;
        }
        // 对齐 C++ CFunction::IfEnemy(怪物camp, 英雄camp)（SSAI_Hero.cpp:338）：附加敌对校验
        if (!campRelationService.isEnemy(target, hero)) {
            return Result.FAILURE;
        }

        int absorbSlot = 0;
        // 对齐 C++：检查英雄是否有可吸收的怪物（getAbsorbMonsterTypeId(slot) != 0）
        if (heroService.getAbsorbMonsterTypeId(hero, 0) != 0) {
            absorbSlot = 0;
        }
        if (heroService.getAbsorbMonsterTypeId(hero, 1) != 0) {
            absorbSlot = 1;
        }

        GCToSS.Absorb msg = GCToSS.Absorb.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster)
            .setRemoveid(absorbSlot)
            .build();
        messageSession.submitMessage(playerGuid,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE, msg.toByteArray());
        return Result.RUNNING;

    }
}
