package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoUtils;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppUtils;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattlePathCacheService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;

/**
 * 每场战斗 runtime 的创建入口：持有编译期 DI 的图工厂，退化成薄壳。
 *
 * <p>进程级单例集合由 {@code ProcessGraphEntry} 启动壳在构造期一次性传入根组件；
 * 本工厂只接收装配结果（组件工厂 + 单例集合），SHALL NOT 自行构建图、SHALL NOT 容器反查、
 * SHALL NOT 保留 setter 绕行或字段兜底。
 */
public class BattleSessionRuntimeFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSessionRuntimeFactory.class);

    private final SceneProcessConfig config;

    private ProcessSingletonSeed seed;

    private BattleComponent.Factory battleComponentFactory;

    /**
     * @param config 启动壳配置对象（进程级构造参数）
     */
    public BattleSessionRuntimeFactory(SceneProcessConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    /**
     * 由启动壳接线：注入根组件产出的每场战斗组件工厂与进程级单例集合。
     *
     * @param componentFactory 每场战斗组件工厂
     * @param seed             进程级单例显式集合
     */
    public void initialize(BattleComponent.Factory componentFactory, ProcessSingletonSeed seed) {
        this.battleComponentFactory = Objects.requireNonNull(componentFactory, "componentFactory");
        this.seed = Objects.requireNonNull(seed, "seed");
    }

    /** 创建并启动一场战斗（保留既有入口，供工厂测试与非建战路径使用）。 */
    public BattleRuntime createStartedRuntime(long battleId,
        BattleType battleType,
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
        BattleType battleType,
        Integer mapId,
        Integer maxPlayers,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        ProcessSingletonSeed currentSeed = Objects.requireNonNull(seed, "process graph is not initialized");
        BattleComponent.Factory factory = Objects.requireNonNull(battleComponentFactory,
            "battle component factory is not initialized");
        BattleInfo battleInfo = createBattleInfo(battleId, battleType, mapId, maxPlayers);
        String battleName = String.format("Battle-%d-%s-%d", battleId, battleType, mapId);
        BattleSeed battleSeed = new BattleSeed(battleId, battleName, config.getMiniBattleObjNum(), battleType,
            battleOutbound, battleUnicastOutbound);
        BattleComponent battleComponent = factory.create(battleSeed);
        BattleSession battleSession = battleComponent.battleSession();
        // 每场战斗持有自己的消息路由器（@BattleScope），不再有进程级 processor 广播。
        battleSession.setBattleMessageRouter(battleComponent.battleMessageRouter());
        battleSession.setBattleInfo(battleInfo); // 对齐 C++ CSSBattle 持有 BattleInfo 元数据
        // 进程级单例由图入口一次性传入，战斗级实例不走容器
        battleSession.setGuideHurtBuildConfig(currentSeed.getGuideHurtBuildConfig());
        battleSession.setMapObjConfig(currentSeed.getMapObjConfig());
        battleSession.setAltarBornNpcConfig(currentSeed.getAltarBornNpcConfig());
        battleSession.setCommonWildMonsterConfig(currentSeed.getCommonWildMonsterConfig());
        battleSession.setGuideBornNpcConfig(currentSeed.getGuideBornNpcConfig());
        battleSession.setRobotAiConfig(currentSeed.getRobotAiConfig());
        battleSession.setPassiveSkillConfig(currentSeed.getPassiveSkillConfig());
        battleSession.setSkillConfig(currentSeed.getSkillConfig());
        battleSession.setUnitConfig(currentSeed.getUnitConfig());
        battleSession.setMapBaseConfig(currentSeed.getMapBaseConfig());
        // per-battle 业务 service：随战斗创建，状态不跨战斗共享（对齐 C++ 里 CSSBattle 的成员语义）
        battleSession.setFinishRules(new BattleFinishRulesService(currentSeed.getMapBaseConfig(),
            currentSeed.getProtectConfig()));
        MoveRejectStateSyncService rejectSync =
            new MoveRejectStateSyncService(currentSeed.getEnhancedBattleSessionManager());
        battleSession.setMoveRejectStateSyncService(rejectSync);
        battleSession.setMovementAppService(new BattleMovementAppUtils(
            battleSession.getThreadContext(),
            battleSession,
            battleSession.getPlayerRuntimeService(),
            rejectSync,
            new NavigationService(new BattlePathCacheService()),
            uid -> BattleInfoUtils.getUserBattleInfo(battleInfo, uid)));
        configureSession(battleInfo, battleSession, mapId, battleOutbound, battleUnicastOutbound);
        return new BattleRuntime(battleInfo, battleSession);
    }

    private BattleInfo createBattleInfo(long battleId,
        BattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        BattleInfo battle = new BattleInfo();
        refreshBattleInfo(battle, battleType, mapId, maxPlayers);
        battle.setBattleId(battleId);
        return battle;
    }

    private void refreshBattleInfo(BattleInfo battle,
        BattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        long now = System.currentTimeMillis();
        BattleInfoUtils.setStatus(battle, BattleState.SELECTING_HERO);
        battle.setBattleType(battleType);
        BattleInfoUtils.setMapId(battle, mapId);
        BattleInfoUtils.setMaxPlayers(battle, maxPlayers);
        battle.setStartTime(now);
        battle.setHeartBeatTime(now);
    }

    private void configureSession(BattleInfo battleInfo,
        BattleSession battleSession,
        Integer mapId,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        battleSession.setMapId(mapId);
        long randomSeed = System.currentTimeMillis() / 1000L;
        if (randomSeed <= 0L) {
            randomSeed = 1L;
        }
        battleSession.setRandomSeed(randomSeed);

        NavMapManager navMapManager = seed.getNavMapManager();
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
            seed.getCommonWildMonsterConfig().applyToSession(effectiveMapId, battleSession);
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
        battleSession.setPlayerBattleStatsProvider(uid -> BattleInfoUtils.getUserBattleInfo(battleInfo, uid));
        // 心跳阶段推进系统：进程级 BattleService + 本场 BattleInfo，由 owner 线程 100ms 节拍驱动。
        var battleService = seed.getBattleService();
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
