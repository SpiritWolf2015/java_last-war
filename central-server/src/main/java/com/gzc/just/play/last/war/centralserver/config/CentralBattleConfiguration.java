package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.centralserver.battle.BattleAchievementFacade;
import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.battle.BattleRewardProperties;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;

/**
 * 中心服 battle 层的显式工厂清单：替代业务类上的构造型注解扫描（8.2d-2-3 第三子批）。
 *
 * <p>bean 名沿用原显式名，SHALL NOT 改名；6 个类由本类显式构造，
 * 字段依赖由 {@code CentralRuntimeBootstrap} 显式注入，生命周期由启动壳显式 init/close 调用，
 * SHALL NOT 依赖容器回调。构造器化收敛留后续子批。
 */
public class CentralBattleConfiguration {

    /** 构造战斗成就门面。 */
    public BattleAchievementFacade battleAchievementFacade() {
        return new BattleAchievementFacade();
    }

    /** 构造战斗 ID 生成器。 */
    public BattleIdGenerator battleIdGenerator() {
        return new BattleIdGenerator();
    }

    /** 构造战斗管理器（被图入口 / seed 注入，SHALL 保持 bean 形态）。 */
    public BattleManager battleManager() {
        return new BattleManager();
    }

    /** 构造战斗对账服务。 */
    public BattleReconciliationService battleReconciliationService() {
        return new BattleReconciliationService();
    }

    /** 构造战斗奖励配置值对象。 */
    public BattleRewardProperties battleRewardProperties() {
        return new BattleRewardProperties();
    }

    /** 构造战斗结算服务。 */
    public BattleSettlementService battleSettlementService() {
        return new BattleSettlementService();
    }
}
