package com.gzc.just.play.last.war.centralserver.config;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.centralserver.battle.BattleAchievementFacade;
import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;
import com.gzc.just.play.last.war.centralserver.battle.GuideBattleSettlementService;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralRuntimeBootstrap;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsSkillCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.service.AskUserGoHallService;
import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;
import com.gzc.just.play.last.war.centralserver.service.GuideLoginService;
import com.gzc.just.play.last.war.centralserver.service.GuideStepCompService;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;

/**
 * 中心服进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface CentralRuntimeComponent {

    /** 获取由图构造的 AiRobotNameCfgManager。 */
    AiRobotNameCfgManager aiRobotNameCfgManager();

    /** 获取由图构造的 AskUserGoHallService。 */
    AskUserGoHallService askUserGoHallService();

    /** 获取由图构造的 BattleAchievementFacade。 */
    BattleAchievementFacade battleAchievementFacade();

    /** 获取由图构造的 BattleIdGenerator。 */
    BattleIdGenerator battleIdGenerator();

    /** 获取由图构造的 BattleManager。 */
    BattleManager battleManager();

    /** 获取由图构造的 BattleReconciliationService。 */
    BattleReconciliationService battleReconciliationService();

    /** 获取由图构造的 BattleSettlementService。 */
    BattleSettlementService battleSettlementService();

    /** 获取由图构造的 CentralServerConfig。 */
    CentralServerConfig centralServerConfig();

    /** 获取由图构造的 CsCfgManager。 */
    CsCfgManager csCfgManager();

    /** 获取由图构造的 CsSkillCfgManager。 */
    CsSkillCfgManager csSkillCfgManager();

    /** 获取由图构造的 CsUserCfgManager。 */
    CsUserCfgManager csUserCfgManager();

    /** 获取由图构造的 DevUnlockCfgManager。 */
    DevUnlockCfgManager devUnlockCfgManager();

    /** 获取由图构造的 GuideAwardCfgManager。 */
    GuideAwardCfgManager guideAwardCfgManager();

    /** 获取由图构造的 GuideBattleCreationService。 */
    GuideBattleCreationService guideBattleCreationService();

    /** 获取由图构造的 GuideBattleSettlementService。 */
    GuideBattleSettlementService guideBattleSettlementService();

    /** 获取由图构造的 GuideLoginService。 */
    GuideLoginService guideLoginService();

    /** 获取由图构造的 GuideStepCompService。 */
    GuideStepCompService guideStepCompService();

    /** 获取由图构造的 GuideStepDao。 */
    GuideStepDao guideStepDao();

    /** 获取由图构造的 MapLogicCfgManager。 */
    MapLogicCfgManager mapLogicCfgManager();

    /** 获取由图构造的 NacosServiceRegistry。 */
    NacosServiceRegistry nacosServiceRegistry();

    /** 获取由图构造的 SceneServerRegistry。 */
    SceneServerRegistry sceneServerRegistry();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 获取由图构造的 MatchmakingService。 */
    MatchmakingService matchmakingService();

    /** 获取由图构造的 RankingService。 */
    RankingService rankingService();

    /** 获取由图构造的 ServerStatusService。 */
    ServerStatusService serverStatusService();

    /** 获取由图构造的 CentralRuntimeBootstrap。 */
    CentralRuntimeBootstrap centralRuntimeBootstrap();

    /** 由图构造的静态工厂入口。 */
    static CentralRuntimeComponent create() {
        return DaggerCentralRuntimeComponent.create();
    }
}
