package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotPathRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/** 行为树节点单测的公共依赖集合，避免每个测试文件重复构造 9 个无状态 service。 */
public final class RobotNodeDeps {

    private RobotNodeDeps() {
    }

    public static BattleAiNodeDeps create() {
        return new BattleAiNodeDeps(QuerySupport.unitQuery(), new AiConfigFactory(),
            new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new ProcessPositionQueryDao()),
                QuerySupport.unitQuery(),
                new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
                new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                new CampRelationService(new ProcessGameObjectCampQueryDao())),
            new CampRelationService(new ProcessGameObjectCampQueryDao()),
            HeroServices.SERVICE, new GameUnitWriteDao(new SkillStateAccessImpl()),
            new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
            new NpcAiKindService(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                new ProcessNpcQueryDao(), new ProcessGameUnitQueryDao()),
            new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()), null);
    }
}
