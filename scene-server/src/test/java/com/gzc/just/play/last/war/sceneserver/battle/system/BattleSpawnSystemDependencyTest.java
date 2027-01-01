package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchTestSupport;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * BattleSpawnSystem 构造依赖的回归守卫：构造 SHALL NOT 回调战斗上下文取 registry 句柄。
 */
@DisplayName("BattleSpawnSystem 构造依赖：不回调战斗上下文取 registry 句柄")
class BattleSpawnSystemDependencyTest {

    @Test
    @DisplayName("构造 SHALL NOT 调用战斗上下文的 registry getter")
    void constructionShouldNotFetchRegistryHandlesFromContext() {
        BattleSession session = mock(BattleSession.class);
        BattleCapabilityBundle bundle = mock(BattleCapabilityBundle.class);
        BattlePlayerLookup playerLookup = mock(BattlePlayerLookup.class);
        BattleUnitLookup unitLookup = mock(BattleUnitLookup.class);
        new BattleSpawnSystem(bundle,
            bundle,
            bundle, bundle,
                bundle,
                    bundle,
                        playerLookup, unitLookup, SceneFunctionSwitchTestSupport.allEnabled(),
                QuerySupport.unitQuery(), HeroServices.SERVICE, new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                new AbsorbFpChangeService(new GameUnitWriteDao(
                                    new SkillStateAccessImpl()),
                                    QuerySupport.unitQuery(),
                    new GameUnitTableDao()), new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new NpcService(new BattlePojoQueryDao(),
                        new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                new GameObjectCampService(), new NpcWriteDao(), BattleValueFactoryServices.DAO);
        verify(session, never()).getPlayerRegistry();
        verify(session, never()).getUnitRegistry();
    }
}
