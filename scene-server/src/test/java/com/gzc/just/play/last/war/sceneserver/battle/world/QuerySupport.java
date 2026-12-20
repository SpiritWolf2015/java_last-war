package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;

/** 查询 / 能力域承接者的单测公共构造，避免每个测试文件重复 new 一串无状态 service。 */
public final class QuerySupport {

    private QuerySupport() {
    }

    public static GameUnitQueryDao dao() {
        return new GameUnitQueryDao();
    }

    public static BattleUnitAccessFallbackService access() {
        UnitCapabilityProvider provider = new UnitCapabilityProvider();
        return new BattleUnitAccessFallbackService(new BattleUnitCombatService(provider),
                        new BattleUnitBehaviorService(new NpcAiKindService(new NpcService())),
                new BattleUnitMovementService(provider),
            new GameObjectService(), new SkillStateService(), new BattleMathService(), dao());
    }
}
