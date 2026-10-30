package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 负责 battle runtime 的装配：BattleInfo + BattleSession + runtime 依赖注入。
 */
@Component
public class BattleSessionRuntimeFactory {

    private static final Logger logger = LoggerFactory.getLogger(BattleSessionRuntimeFactory.class);
    /**
     * 动态单位 objguid 的起点（对齐 C++ SSKernelCfg.xml 的 MiniBattleObjNum）。
     * 必须大于所有地图配置里的静态 objIdx 最大值（当前三张图最大为 111）。
     */
    @Value("${lastwar.battle.mini-battle-obj-num:112}")
    private long miniBattleObjNum;


    private final NavMapManager navMapManager;
    private final GuideHurtBuildConfigManager guideHurtBuildConfig;
    private final MapObjConfigManager mapObjConfig;
    private final AltarBornNpcConfigManager altarBornNpcConfig;
    private final CommonWildMonsterConfigManager commonWildMonsterConfig;
    private final GuideBornNpcConfigManager guideBornNpcConfig;
    private final RobotAiConfigManager robotAiConfig;
    private final PassiveSkillConfigManager passiveSkillConfig;
    private final SkillConfigManager skillConfig;
    private final UnitConfigManager unitConfig;

    /**
     * 战斗结束规则判定（进程级单例）。走 setter 注入而非构造器：构造器参数已被多处测试直接调用，
     * 加参数会让它们全部跟着改；未注入时 BattleSession 侧为 null，按“不做结束判定”处理。
     */
    private BattleFinishRulesService finishRules;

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
        this.navMapManager = navMapManager;
        this.guideHurtBuildConfig = guideHurtBuildConfig;
        this.mapObjConfig = mapObjConfig;
        this.altarBornNpcConfig = altarBornNpcConfig;
        this.commonWildMonsterConfig = commonWildMonsterConfig;
        this.guideBornNpcConfig = guideBornNpcConfig;
        this.robotAiConfig = robotAiConfig;
        this.passiveSkillConfig = passiveSkillConfig;
        this.skillConfig = skillConfig;
        this.unitConfig = unitConfig;
    }

    /**
     * 兵线/基地配置（进程级单例）。同样走 setter 注入而非构造器：构造器参数已被多处测试直接调用，
     * 加参数会让它们全部跟着改；未注入时 BattleSession 侧用自己的实例兜底。
     */
    private MapBaseConfigManager mapBaseConfig;

    @Autowired
    public void setFinishRules(BattleFinishRulesService finishRules) {
        this.finishRules = finishRules;
    }

    @Autowired
    public void setMapBaseConfig(MapBaseConfigManager mapBaseConfig) {
        this.mapBaseConfig = mapBaseConfig;
    }

    public BattleRuntime createStartedRuntime(long battleId,
                                              BattleInfo.BattleType battleType,
                                              Integer mapId,
                                              Integer maxPlayers,
                                              BattleMessageProcessor battleMessageProcessor,
                                              BattleOutbound battleOutbound,
                                              BattleUnicastOutbound battleUnicastOutbound) {
        BattleInfo battleInfo = createBattleInfo(battleId, battleType, mapId, maxPlayers);
        String battleName = String.format("Battle-%d-%s-%d", battleId, battleType, mapId);
        BattleSession battleSession = createBattleSession(battleId, battleName, battleType);
        battleSession.setBattleInfo(battleInfo); // 对齐 C++ CSSBattle 持有 BattleInfo 元数据
        // 进程级单例由容器注入（BattleSession 是每战斗一份的运行时对象，不走容器，
        // 因此由 factory 把容器里的单例传进去，不自己 new 出第二份）
        battleSession.setGuideHurtBuildConfig(guideHurtBuildConfig);
        battleSession.setMapObjConfig(mapObjConfig);
        battleSession.setAltarBornNpcConfig(altarBornNpcConfig);
        battleSession.setCommonWildMonsterConfig(commonWildMonsterConfig);
        battleSession.setGuideBornNpcConfig(guideBornNpcConfig);
        battleSession.setRobotAiConfig(robotAiConfig);
        battleSession.setPassiveSkillConfig(passiveSkillConfig);
        battleSession.setSkillConfig(skillConfig);
        battleSession.setUnitConfig(unitConfig);
        battleSession.setMapBaseConfig(mapBaseConfig);
        battleSession.setFinishRules(finishRules);
        configureSession(battleInfo, battleSession, mapId, battleMessageProcessor, battleOutbound, battleUnicastOutbound, true);
        battleSession.start();
        return new BattleRuntime(battleInfo, battleSession);
    }

    public void refreshExistingRuntime(BattleInfo battleInfo,
                                       BattleSession battleSession,
                                       BattleInfo.BattleType battleType,
                                       Integer mapId,
                                       Integer maxPlayers,
                                       BattleMessageProcessor battleMessageProcessor,
                                       BattleOutbound battleOutbound,
                                       BattleUnicastOutbound battleUnicastOutbound) {
        refreshBattleInfo(battleInfo, battleType, mapId, maxPlayers);
        battleSession.setBattleInfo(battleInfo); // 对齐 C++ CSSBattle 持有 BattleInfo 元数据
        configureSession(battleInfo, battleSession, mapId, battleMessageProcessor, battleOutbound, battleUnicastOutbound, false);
    }

    public boolean requiresRuntimeReplacement(BattleSession existingSession, BattleInfo.BattleType requestedType) {
        if (existingSession == null) {
            return false;
        }
        return existingSession.supportsGuideBattleSpecialization() != isGuideBattleRuntimeType(requestedType);
    }

    private BattleSession createBattleSession(long battleId, String battleName, BattleInfo.BattleType battleType) {
        if (isGuideBattleRuntimeType(battleType)) {
            return new GuideBattleSession(battleId, battleName, miniBattleObjNum);
        }
        return new BattleSession(battleId, battleName, miniBattleObjNum);
    }

    private boolean isGuideBattleRuntimeType(BattleInfo.BattleType battleType) {
        return battleType == BattleInfo.BattleType.GUIDE1;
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
                                  BattleMessageProcessor battleMessageProcessor,
                                  BattleOutbound battleOutbound,
                                  BattleUnicastOutbound battleUnicastOutbound,
                                  boolean resetSeed) {
        battleSession.setMapId(mapId);
        if (resetSeed) {
            long seed = System.currentTimeMillis() / 1000L;
            if (seed <= 0L) {
                seed = 1L;
            }
            battleSession.setRandomSeed(seed);
        }

        if (navMapManager != null) {
            battleSession.setNavMap(navMapManager.getNavMap(mapId));
        }

        // 对齐 C++ `LoadMapData()` + `LoadMapConfigNpc()` + `InitBattleParamCfg()`
        int effectiveMapId = mapId == null ? 0 : mapId;
        if (effectiveMapId > 0) {
            BattleMapNpcManager mapNpcMgr = battleSession.getMapNpcManager();
            if (mapNpcMgr != null) {
                mapNpcMgr.ensureNavMapLoaded(effectiveMapId, battleSession.getNavMap());
            }
            commonWildMonsterConfig.applyToSession(effectiveMapId, battleSession);
            // 对齐 C++ InitBattleParamCfg()：设置兵线小兵首次出兵 CD（BatmanDelay）。
            // 兵线出兵只是战斗的一项可选能力，任何异常都不能中断战斗装配（否则英雄/建筑都建不出来）。
            try {
                battleSession.initSolderBorn(effectiveMapId);
            } catch (Exception e) {
                logger.warn("initSolderBorn failed, solder wave disabled: battleId={} mapId={}",
                        battleSession.getBattleId(), effectiveMapId, e);
            }
        }

        if (battleMessageProcessor != null) {
            battleSession.setBattleMessageProcessor(battleMessageProcessor);
        }
        if (battleOutbound != null) {
            battleSession.setBattleOutbound(battleOutbound);
        }
        if (battleUnicastOutbound != null) {
            battleSession.setBattleUnicastOutbound(battleUnicastOutbound);
        }
        battleSession.setPlayerBattleStatsProvider(battleInfo::getUserBattleInfo);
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
