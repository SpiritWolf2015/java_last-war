package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 战斗根对象的装配模块：由每场入参创建战斗根对象并完成集中装配。
 *
 * <p>对齐 4.5：战斗级 service 与进程级配置的装配全部由 {@link BattleAssembler} 承担，
 * 装配逻辑位于本组件（BattleComponent）内，由 Dagger 编译期校验注入参数；
 * {@link BattleSession} 只接收结果，不再自行 new 战斗级对象。
 *
 * <p>阶段 A：{@link UnitRegistry} 与 {@link BattlePlayerRuntimeService} 由
 * {@link BattleContextModule} 在编译期图里提供，作为本 provider 的显式依赖传入，
 * 运行时装配不再自行 new 它们。
 */
@Module
public final class BattleSessionModule {

    /**
     * 由每场入参创建并完成装配的战斗根对象。
     *
     * @param seed 本场战斗入参
     * @param unitRegistry 由图提供的 L0 单位注册表
     * @param playerRuntimeService 由图提供的玩家运行态服务
     * @return 已装配的战斗根对象
     */
    @Provides
    @BattleScope
    BattleSession provideBattleSession(BattleSeed seed, UnitRegistry unitRegistry,
        BattlePlayerRuntimeService playerRuntimeService,
        GuideHurtBuildConfigManager guideHurtBuildConfig,
        MapObjConfigManager mapObjConfig,
        AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideBornNpcConfigManager guideBornNpcConfig,
        RobotAiConfigManager robotAiConfig,
        PassiveSkillConfigManager passiveSkillConfig,
        SkillConfigManager skillConfig,
        UnitConfigManager unitConfig,
        MapBaseConfigManager mapBaseConfig,
        NavMapManager navMapManager, SceneFunctionSwitchManager functionSwitch) {
        BattleSession session;
        if (seed.getBattleType() == SceneBattleType.GUIDE1) {
            session = new GuideBattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
        } else {
            session = new BattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
        }
        BattleAssembler assembler = new BattleAssembler(session, seed, skillConfig, unitConfig, robotAiConfig,
            passiveSkillConfig, guideHurtBuildConfig, mapObjConfig, altarBornNpcConfig, commonWildMonsterConfig,
            guideBornNpcConfig, mapBaseConfig, navMapManager, functionSwitch, unitRegistry, playerRuntimeService);
        session.attachServices(assembler);
        if (session.supportsGuideBattleSpecialization()) {
            session.enableGuideBattleEventRule();
        }
        return session;
    }
}
