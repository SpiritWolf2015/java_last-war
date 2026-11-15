package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.ProcessGraphEntry;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 场景服图入口的显式 bean 清单（8.2c-8b-1b）。
 *
 * <p>原 {@code @Component} 由本配置类的 {@code @Bean} 替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 24 个构造参数按 {@code ProcessGraphEntry} 的 final 字段声明顺序逐项注入，与 Lombok
 * {@code @RequiredArgsConstructor} 生成的构造器签名一一对应；字段上的
 * {@code @PostConstruct} / {@code @PreDestroy} 仍由 Spring 对 {@code @Bean} 返回对象处理。
 */
@Configuration
public class SceneGraphEntryConfiguration {

    /** 构造场景服图入口。 */
    @Bean
    public ProcessGraphEntry processGraphEntry(
        List<SimpleMessageHandler> springHandlers, SceneProcessConfig config,
        BattleSessionRuntimeFactory runtimeFactory, NavMapManager navMapManager,
        GuideHurtBuildConfigManager guideHurtBuildConfig, MapObjConfigManager mapObjConfig,
        AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideBornNpcConfigManager guideBornNpcConfig, RobotAiConfigManager robotAiConfig,
        PassiveSkillConfigManager passiveSkillConfig, SkillConfigManager skillConfig,
        UnitConfigManager unitConfig, EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleFinishProtectConfig protectConfig, MapBaseConfigManager mapBaseConfig,
        BattleService battleService, BattleGoodsService battleGoodsService,
        BattleRecoveryAppService battleRecoveryAppService,
        BattleSpecialActionAppService battleSpecialActionAppService,
        BattleCombatAppService battleCombatAppService,
        BattleEntryAppService battleEntryAppService,
        BattlePhaseAppService battlePhaseAppService, GateServerManager gateServerManager) {
        return new ProcessGraphEntry(springHandlers, config, runtimeFactory, navMapManager,
            guideHurtBuildConfig, mapObjConfig, altarBornNpcConfig, commonWildMonsterConfig,
            guideBornNpcConfig, robotAiConfig, passiveSkillConfig, skillConfig, unitConfig,
            enhancedBattleSessionManager, protectConfig, mapBaseConfig, battleService,
            battleGoodsService, battleRecoveryAppService, battleSpecialActionAppService,
            battleCombatAppService, battleEntryAppService, battlePhaseAppService,
            gateServerManager);
    }
}
