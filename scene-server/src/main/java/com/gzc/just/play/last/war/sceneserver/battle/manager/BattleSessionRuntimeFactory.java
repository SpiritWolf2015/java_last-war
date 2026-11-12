package com.gzc.just.play.last.war.sceneserver.battle.manager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.SpringBridgeModule;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 每场战斗 runtime 的创建入口：持有编译期 DI 的图工厂，退化成薄壳。
 *
 * <p>进程级单例经 {@link SpringBridgeModule} 一次性进入根组件；每场战斗由
 * {@link BattleComponent.Factory} 用本场入参派生独立子组件，战斗根对象是子组件的唯一出口。
 * 战斗级 service 后续阶段逐个迁入对象图后，本工厂仅剩
 * 「组装 BattleInfo + 从图取根对象 + 配置 + 启动」这一条主线。
 */
@Component
public class BattleSessionRuntimeFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSessionRuntimeFactory.class);

    /**
     * 动态单位 objguid 的起点（对齐 C++ SSKernelCfg.xml 的 MiniBattleObjNum）。
     * 必须大于所有地图配置里的静态 objIdx 最大值（当前三张图最大为 111）。
     */
    @Value("${lastwar.battle.mini-battle-obj-num:112}")
    private long miniBattleObjNum;

    /** Spring 进程级单例的桥接模块，Dagger 根组件在构造期一次性读取。 */
    private final SpringBridgeModule bridge;

    /** 每场战斗组件工厂，由进程级根组件提供。 */
    private final BattleComponent.Factory battleComponentFactory;

    public BattleSessionRuntimeFactory(NavMapManager navMapManager,
        GuideHurtBuildConfigManager guideHurtBuildConfig,
        MapObjConfigManager mapObjConfig,
        AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideBornNpcConfigManager guideBornNpcConfig,
        RobotAiConfigManager robotAiConfig,
        PassiveSkillConfigManager passiveSkillConfig,
        SkillConfigManager skillConfig,
        UnitConfigManager unitConfig) {
        this.bridge = new SpringBridgeModule(navMapManager, guideHurtBuildConfig, mapObjConfig,
            altarBornNpcConfig, commonWildMonsterConfig, guideBornNpcConfig, robotAiConfig,
            passiveSkillConfig, skillConfig, unitConfig);
        this.battleComponentFactory = DaggerBattleRootComponent.builder()
            .springBridgeModule(bridge)
            .build()
            .battleComponentFactory();
    }

    /**
     * 移动与回显相关的进程级依赖，用于装配 per-battle service。
     *
     * <p>走 setter 注入而非构造器：EnhancedBattleSessionManager 的构造器依赖本 factory，
     * 构造器互相注入会形成循环；setter 注入由 Spring 在实例化后完成，不受此限。
     */
    @Autowired
    public void setNavigationService(NavigationService navigationService) {
        bridge.setNavigationService(navigationService);
    }

    @Autowired
    public void setEnhancedBattleSessionManager(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        bridge.setEnhancedBattleSessionManager(enhancedBattleSessionManager);
    }

    @Autowired
    public void setProtectConfig(BattleFinishProtectConfig protectConfig) {
        bridge.setProtectConfig(protectConfig);
    }

    @Autowired
    public void setMapBaseConfig(MapBaseConfigManager mapBaseConfig) {
        bridge.setMapBaseConfig(mapBaseConfig);
    }

    /** 战斗消息编排所需的进程级服务：经桥接模块暴露给每场战斗的编译期对象图（F-A 方案 B）。 */
    @Autowired
    public void setBattleService(BattleService battleService) {
        bridge.setBattleService(battleService);
    }

    @Autowired
    public void setBattleGoodsService(BattleGoodsService battleGoodsService) {
        bridge.setBattleGoodsService(battleGoodsService);
    }

    @Autowired
    public void setBattleRecoveryAppService(BattleRecoveryAppService battleRecoveryAppService) {
        bridge.setBattleRecoveryAppService(battleRecoveryAppService);
    }

    @Autowired
    public void setBattleSpecialActionAppService(BattleSpecialActionAppService battleSpecialActionAppService) {
        bridge.setBattleSpecialActionAppService(battleSpecialActionAppService);
    }

    @Autowired
    public void setBattleCombatAppService(BattleCombatAppService battleCombatAppService) {
        bridge.setBattleCombatAppService(battleCombatAppService);
    }

    @Autowired
    public void setBattleEntryAppService(BattleEntryAppService battleEntryAppService) {
        bridge.setBattleEntryAppService(battleEntryAppService);
    }

    @Autowired
    public void setBattlePhaseAppService(BattlePhaseAppService battlePhaseAppService) {
        bridge.setBattlePhaseAppService(battlePhaseAppService);
    }

    @Autowired
    public void setGateServerManager(GateServerManager gateServerManager) {
        bridge.setGateServerManager(gateServerManager);
    }

    /** 创建并启动一场战斗（保留既有入口，供工厂测试与非建战路径使用）。 */
    public BattleRuntime createStartedRuntime(long battleId,
        BattleInfo.BattleType battleType,
        Integer mapId,
        Integer maxPlayers,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        BattleRuntime runtime = createRuntime(battleId, battleType, mapId, maxPlayers,
            battleOutbound, battleUnicastOutbound);
        runtime.getBattleSession().start();
        return runtime;
    }

    /**
     * 装配一场战斗但 SHALL NOT 启动 owner 线程。
     *
     * <p>供建战流程在 start 之前完成全部战斗状态写入，靠线程启动的发布边保证 owner 线程可见，
     * SHALL NOT 依赖并发容器或可见性补丁。
     */
    public BattleRuntime createRuntime(long battleId,
        BattleInfo.BattleType battleType,
        Integer mapId,
        Integer maxPlayers,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        BattleInfo battleInfo = createBattleInfo(battleId, battleType, mapId, maxPlayers);
        String battleName = String.format("Battle-%d-%s-%d", battleId, battleType, mapId);
        BattleSeed seed = new BattleSeed(battleId, battleName, miniBattleObjNum, battleType,
            battleOutbound, battleUnicastOutbound);
        BattleComponent battleComponent = battleComponentFactory.create(seed);
        BattleSession battleSession = battleComponent.battleSession();
        // 每场战斗持有自己的消息路由器（@BattleScope），不再有进程级 processor 广播。
        battleSession.setBattleMessageRouter(battleComponent.battleMessageRouter());
        battleSession.setBattleInfo(battleInfo); // 对齐 C++ CSSBattle 持有 BattleInfo 元数据
        // 进程级单例由桥接模块提供（BattleSession 是每战斗一份的运行时对象，不走容器）
        battleSession.setGuideHurtBuildConfig(bridge.provideGuideHurtBuildConfig());
        battleSession.setMapObjConfig(bridge.provideMapObjConfig());
        battleSession.setAltarBornNpcConfig(bridge.provideAltarBornNpcConfig());
        battleSession.setCommonWildMonsterConfig(bridge.provideCommonWildMonsterConfig());
        battleSession.setGuideBornNpcConfig(bridge.provideGuideBornNpcConfig());
        battleSession.setRobotAiConfig(bridge.provideRobotAiConfig());
        battleSession.setPassiveSkillConfig(bridge.providePassiveSkillConfig());
        battleSession.setSkillConfig(bridge.provideSkillConfig());
        battleSession.setUnitConfig(bridge.provideUnitConfig());
        battleSession.setMapBaseConfig(bridge.provideMapBaseConfig());
        // per-battle 业务 service：随战斗创建，状态不跨战斗共享（对齐 C++ 里 CSSBattle 的成员语义）
        battleSession.setFinishRules(new BattleFinishRulesService(bridge.provideMapBaseConfig(),
            bridge.provideProtectConfig()));
        MoveRejectStateSyncService rejectSync =
            new MoveRejectStateSyncService(bridge.provideEnhancedBattleSessionManager());
        battleSession.setMoveRejectStateSyncService(rejectSync);
        battleSession.setMovementAppService(new BattleMovementAppService(
            battleSession.getThreadContext(),
            battleSession,
            battleSession.getPlayerRuntimeService(),
            rejectSync,
            bridge.provideNavigationService(),
            battleInfo::getUserBattleInfo));
        configureSession(battleInfo, battleSession, mapId, battleOutbound, battleUnicastOutbound);
        return new BattleRuntime(battleInfo, battleSession);
    }

    private BattleInfo createBattleInfo(long battleId,
        BattleInfo.BattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        BattleInfo battle = new BattleInfo();
        refreshBattleInfo(battle, battleType, mapId, maxPlayers);
        battle.setBattleId(battleId);
        return battle;
    }

    private void refreshBattleInfo(BattleInfo battle,
        BattleInfo.BattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        long now = System.currentTimeMillis();
        battle.setStatus(BattleState.SELECTING_HERO);
        battle.setBattleType(battleType);
        battle.setMapId(mapId);
        battle.setMaxPlayers(maxPlayers);
        battle.setStartTime(now);
        battle.setHeartBeatTime(now);
    }

    private void configureSession(BattleInfo battleInfo,
        BattleSession battleSession,
        Integer mapId,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        battleSession.setMapId(mapId);
        long seed = System.currentTimeMillis() / 1000L;
        if (seed <= 0L) {
            seed = 1L;
        }
        battleSession.setRandomSeed(seed);

        NavMapManager navMapManager = bridge.provideNavMapManager();
        if (navMapManager != null) {
            battleSession.setNavMap(navMapManager.getNavMap(mapId));
        }

        // 对齐 C++ LoadMapData() + LoadMapConfigNpc() + InitBattleParamCfg()
        int effectiveMapId = mapId == null ? 0 : mapId;
        if (effectiveMapId > 0) {
            BattleMapNpcManager mapNpcMgr = battleSession.getMapNpcManager();
            if (mapNpcMgr != null) {
                mapNpcMgr.ensureNavMapLoaded(effectiveMapId, battleSession.getNavMap());
            }
            bridge.provideCommonWildMonsterConfig().applyToSession(effectiveMapId, battleSession);
            // 对齐 C++ InitBattleParamCfg()：设置兵线小兵首次出兵 CD（BatmanDelay）。
            // 兵线出兵只是战斗的一项可选能力，任何异常都不能中断战斗装配（否则英雄/建筑都建不出来）。
            try {
                battleSession.initSolderBorn(effectiveMapId);
            } catch (Exception e) {
                LOGGER.warn("initSolderBorn failed, solder wave disabled: battleId={} mapId={}",
                    battleSession.getBattleId(), effectiveMapId, e);
            }
        }

        if (battleOutbound != null) {
            battleSession.setBattleOutbound(battleOutbound);
        }
        if (battleUnicastOutbound != null) {
            battleSession.setBattleUnicastOutbound(battleUnicastOutbound);
        }
        battleSession.setPlayerBattleStatsProvider(battleInfo::getUserBattleInfo);
        // 心跳阶段推进系统：进程级 BattleService + 本场 BattleInfo，由 owner 线程 100ms 节拍驱动。
        // 无容器 / standalone 场景可能未提供 BattleService，此时保持默认空委托，不影响其它 tick 阶段。
        var battleService = bridge.provideBattleService();
        if (battleService != null) {
            battleSession.setHeartbeatTickDelegate(
                new BattleHeartbeatTickSystem(battleService, battleInfo)::tick);
        }
    }

    public static final class BattleRuntime {
        private final BattleInfo battleInfo;

        private final BattleSession battleSession;

        public BattleRuntime(BattleInfo battleInfo, BattleSession battleSession) {
            this.battleInfo = battleInfo;
            this.battleSession = battleSession;
        }

        public BattleInfo getBattleInfo() {
            return battleInfo;
        }

        public BattleSession getBattleSession() {
            return battleSession;
        }
    }
}
