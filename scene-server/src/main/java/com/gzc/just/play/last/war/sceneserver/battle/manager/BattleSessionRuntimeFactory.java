package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import java.util.function.LongConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * 每场战斗 runtime 的创建入口：持有编译期 DI 的图工厂，退化成薄壳。
 *
 * <p>进程级单例集合由 {@code ProcessGraphEntry} 启动壳在构造期一次性传入根组件；
 * 本工厂只接收装配结果（组件工厂 + 单例集合），SHALL NOT 自行构建图、SHALL NOT 容器反查、
 * SHALL NOT 保留 setter 绕行或字段兜底。
 */
public class BattleSessionRuntimeFactory {

    private final BattleInfoService battleInfoService = new BattleInfoService();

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
        SceneBattleType battleType,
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
        SceneBattleType battleType,
        Integer mapId,
        Integer maxPlayers,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        ProcessSingletonSeed currentSeed = Objects.requireNonNull(seed, "process graph is not initialized");
        BattleComponent.Factory factory = Objects.requireNonNull(battleComponentFactory,
            "battle component factory is not initialized");
        BattleInfo battleInfo = createBattleInfo(battleId, battleType, mapId, maxPlayers);
        String battleName = String.format("Battle-%d-%s-%d", battleId, battleType, mapId);
        long randomSeed = System.currentTimeMillis() / 1000L;
        if (randomSeed <= 0L) {
            randomSeed = 1L;
        }
        GridNavMap navMap = currentSeed.getNavMapManager() == null ? null
            : currentSeed.getNavMapManager().getNavMap(mapId);
        LongConsumer heartbeatTickDelegate = null;
        if (currentSeed.getBattleService() != null) {
            heartbeatTickDelegate = new BattlePhaseHeartbeatDelegate(
                new BattleHeartbeatTickSystem(currentSeed.getBattleService(), battleInfo));
        }
        // 全部运行期入参一次性绑定进图，由图初始化阶段读取，SHALL NOT 再经 setter 兜底透传。
        BattleSeed battleSeed = new BattleSeed(battleId, battleName, config.getMiniBattleObjNum(),
            battleType, battleOutbound, battleUnicastOutbound, mapId, battleInfo, randomSeed,
            navMap, new BattleInfoStatsProvider(battleInfo), heartbeatTickDelegate);
        BattleComponent battleComponent = factory.create(battleSeed);
        BattleSession battleSession = battleComponent.battleSession();
        // 消息路由器由组件出口提供（注入初始化器会形成编译期环），在此接线。
        battleSession.setBattleMessageRouter(battleComponent.battleMessageRouter());
        configureSession(battleSession, mapId);
        return new BattleRuntime(battleInfo, battleSession, battleComponent.hurtRuleService());
    }

    private BattleInfo createBattleInfo(long battleId,
        SceneBattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        BattleInfo battle = new BattleInfo();
        refreshBattleInfo(battle, battleType, mapId, maxPlayers);
        battle.setBattleId(battleId);
        return battle;
    }

    private void refreshBattleInfo(BattleInfo battle,
        SceneBattleType battleType,
        Integer mapId,
        Integer maxPlayers) {
        long now = System.currentTimeMillis();
        battleInfoService.setStatus(battle, BattleState.SELECTING_HERO);
        battle.setBattleType(battleType);
        battleInfoService.setMapId(battle, mapId);
        battleInfoService.setMaxPlayers(battle, maxPlayers);
        battle.setStartTime(now);
        battle.setHeartBeatTime(now);
    }

    private void configureSession(BattleSession battleSession, Integer mapId) {
        // 对齐 C++ LoadMapData() + LoadMapConfigNpc() + InitBattleParamCfg()
        int effectiveMapId = mapId == null ? 0 : mapId;
        if (effectiveMapId > 0) {
            BattleMapNpcManager mapNpcMgr = battleSession.getMapNpcManager();
            if (mapNpcMgr != null) {
                mapNpcMgr.ensureNavMapLoaded(effectiveMapId, battleSession.getNavMap());
            }
            seed.getCommonWildMonsterConfig().applyToSession(effectiveMapId,
                battleSession.getCapabilityBundle());
            // 对齐 C++ InitBattleParamCfg()：设置兵线小兵首次出兵 CD（BatmanDelay）。
            // 兵线出兵只是战斗的一项可选能力，任何异常都不能中断战斗装配。
            try {
                battleSession.initSolderBorn(effectiveMapId);
            } catch (Exception e) {
                LOGGER.warn("initSolderBorn failed, solder wave disabled: battleId={} mapId={}",
                    battleSession.getCapabilityBundle().getBattleId(), effectiveMapId, e);
            }
        }
    }

}
