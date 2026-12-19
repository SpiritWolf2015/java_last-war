package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeAct_PutAltarMonster(90008)`：向锁定祭坛投放已吸附怪物。
 * <p>
 * C++ 语义要点：
 * - 从吸附槽位中取第一个非空怪物类型；
 * - 读取当前锁定目标作为祭坛；
 * - 发起 ReportAltarStrawSolder(altarId, monsterTypeId)。
 */
public class RobotPutAltarMonsterAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    public RobotPutAltarMonsterAction(String name, BattleAiNodeDeps deps) {

        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.heroService = deps.getHeroService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleMessageGateway session = gameUnitQueryService.getMessageGateway(unit);
        if (session == null || !(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(hero);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        int monsterTypeId = 0;

        for (int i = 0; i < 2; i++) {
            int t = heroService.getAbsorbMonsterTypeId(hero, i);
            if (t > 0) {
                monsterTypeId = t;
                break;
            }
        }
        if (monsterTypeId <= 0) {
            return Result.FAILURE;
        }

        long lockedTarget = unit.getLockedTargetObjGuid();
        if (lockedTarget <= 0 || lockedTarget > Integer.MAX_VALUE) {
            return Result.FAILURE;
        }

        int altarId = (int) lockedTarget;
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder)
            .setIndex(altarId)
            .setType(monsterTypeId)
            .build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
            msg.toByteArray());
        return Result.RUNNING;

    }
}
