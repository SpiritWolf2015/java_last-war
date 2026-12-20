package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcService;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotPathRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;

/** 行为树节点单测的公共依赖集合，避免每个测试文件重复构造 9 个无状态 service。 */
public final class RobotNodeDeps {

    private RobotNodeDeps() {
    }

    public static BattleAiNodeDeps create() {
        return new BattleAiNodeDeps(new GameUnitQueryService(), new AIConfigService(),
            new HeroAutoAttackService(), new CampRelationService(),
            new HeroService(), new GameUnitWriteDao(), new NpcService(),
            new NpcAiKindService(new NpcService()), new RobotPathRuntimeService());
    }
}
