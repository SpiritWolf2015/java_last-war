package com.gzc.just.play.last.war.allinone.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * all-in-one 各模块显式 bean 清单配置类的唯一 {@code @Import} 装配点（8.2c-8b-1c-A）。
 *
 * <p>把 8.2d 以来各模块新建的显式 bean 清单 / 图入口配置类集中显式导入，
 * 为 8.2c-8b-1d 收窄 {@code @ComponentScan} 做准备：收窄后这些配置类不再依赖组件扫描即可注册。
 * 当前 {@code @ComponentScan} 仍扫描 8 个包，Spring 对同一配置类按类名去重，SHALL NOT 出现双轨入口。
 *
 * <p>8.2c-8b-1c-A 先收录 29 个类级别无条件的显式 bean 清单 / 图入口配置类；
 * 8.2c-8b-1c-B-1 再收口 9 个带条件 / 自动配置类（common.share.* 、
 * {@code RedisConfig} / {@code DataSourceConfig} 等），1c-B-2 追加
 * {@code SceneConfigManagerConfiguration}，1c-B-3 再按类显式导入 common.share 11 个组件类，
 * 共 50 项。
 *
 * <p>8.2c-8b-1d-1 按用户裁定「补齐后严格收窄」再按类显式导入 27 个仍只靠
 * {@code @ComponentScan} 注册的类（central 9 / common 15 / scene 3），共 77 项；
 * SHALL NOT 清除其构造型注解（条件 bean 永久例外不变）、SHALL NOT 删除（疑似死代码另开 change）。
 * {@code BattleRewardProperties} / {@code RobotClientProperties} 已有显式 {@code @Bean} 落点、
 * {@code SceneNettyServer} 由启动类直接 {@code @Import}，三者不重复导入以免双 bean；
 * 14 个 JPA {@code @Repository} 接口由 {@code @EnableJpaRepositories} 独立扫描、
 * 3 个 allinone 启动壳类在收窄后的扫描范围内，均无需导入。
 * 当前 {@code @ComponentScan} 仍扫 8 个包，Spring 对已被扫描注册的类忽略重复 import，
 * 1d-2 收窄扫描后这些 import 才生效；条件语义仍由类级 {@code @ConditionalOn*} / {@code @Profile} 保留。
 *
 * <p>1c-B-3 的 11 个类是 {@code @Component} / {@code @Service} / {@code @Aspect} 而非 {@code @Configuration}：
 * 按类 {@code @Import} SHALL NOT 清除其构造型注解、SHALL NOT 删除（条件 bean 永久例外、
 * 疑似死代码另开 change 的既有裁定不变）；当前 {@code @ComponentScan} 仍扫 common 包，
 * Spring 对「已被扫描注册的 non-imported 类」忽略重复 import，SHALL NOT 出现双 bean；
 * 1d 收窄扫描后这些 import 才生效，条件语义仍由类级 {@code @ConditionalOn*} 保留。 * {@code @Import} 不绕过 {@code @Profile} / {@code @ConditionalOn*}，且与扫描按类名去重；
 * 其中 {@code AutoConfiguration} 自带 {@code @Import} 链（含 3 个本清单已列类），重复项由 Spring 去重。
 * 条件解析顺序风险已由 8.2c-8b-1c-B-1 的 all-in-one 启动实证确认（启动成功 + 五服按序就绪）。
 */
@Configuration
@Import({
    // common 显式装配点
    com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig.class,
    // balance-server
    com.gzc.just.play.last.war.balanceserver.config.BalanceGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration.class,
    // gate-server
    com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig.class,
    com.gzc.just.play.last.war.gateserver.config.GateGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.gateserver.config.GateServerConfiguration.class,
    // login-server
    com.gzc.just.play.last.war.loginserver.config.LoginGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.loginserver.config.LoginServerConfiguration.class,
    com.gzc.just.play.last.war.loginserver.config.SDKConfig.class,
    // robot-client
    com.gzc.just.play.last.war.robotclient.config.RobotGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.robotclient.config.RobotServerConfiguration.class,
    // scene-server
    com.gzc.just.play.last.war.sceneserver.config.PerformanceConfig.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneConfigManagerConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneHandlerConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneMiscConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneServiceConfiguration.class,
    // central-server
    com.gzc.just.play.last.war.centralserver.config.CentralBattleConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig.class,
    com.gzc.just.play.last.war.centralserver.config.CentralGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralHandlerConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralMiscConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralNettyConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralServerConfig.class,
    com.gzc.just.play.last.war.centralserver.config.CentralServiceConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.SecurityConfig.class,
    // all-in-one
    com.gzc.just.play.last.war.allinone.config.AllInOneConfiguration.class,
    com.gzc.just.play.last.war.allinone.robot.AllInOneRobotConfig.class,
    // 1c-B-1：common.share.* 自动配置（AutoConfiguration 自带 @Import 链，Spring 按类名去重）
    com.gzc.just.play.last.war.common.share.config.AutoConfiguration.class,
    com.gzc.just.play.last.war.common.share.config.AllInOneConfig.class,
    com.gzc.just.play.last.war.common.share.config.DataAccessConfig.class,
    com.gzc.just.play.last.war.common.share.config.SQLiteDataSourceConfig.class,
    com.gzc.just.play.last.war.common.share.config.DevAllInOneAutoConfiguration.class,
    com.gzc.just.play.last.war.common.share.cache.CacheConfig.class,
    com.gzc.just.play.last.war.common.share.persistence.DatabaseConfig.class,
    // 1c-B-1：带条件的启动壳 / 中心服配置
    com.gzc.just.play.last.war.allinone.config.DataSourceConfig.class,
    com.gzc.just.play.last.war.centralserver.config.RedisConfig.class,
    // 1c-B-3：common.share 组件类按类显式导入（不清注解、不删除；收窄扫描后生效）
    com.gzc.just.play.last.war.common.share.cache.CacheManager.class,
    com.gzc.just.play.last.war.common.share.communication.MessageBus.class,
    com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService.class,
    com.gzc.just.play.last.war.common.share.distributed.DistributedLock.class,
    com.gzc.just.play.last.war.common.share.distributed.LoadBalancer.class,
    com.gzc.just.play.last.war.common.share.distributed.ServerRegistry.class,
    com.gzc.just.play.last.war.common.share.performance.AsyncTaskExecutor.class,
    com.gzc.just.play.last.war.common.share.performance.PerformanceAspect.class,
    com.gzc.just.play.last.war.common.share.performance.PerformanceMonitor.class,
    com.gzc.just.play.last.war.common.share.performance.VirtualThreadManager.class,
    com.gzc.just.play.last.war.common.share.service.DataAccessManager.class,
    // 1d-1：收窄扫描前置补齐（27 个仍只靠 @ComponentScan 注册的类，按类显式导入）
    // central-server（含 3 个条件 bean）
    com.gzc.just.play.last.war.centralserver.cache.CacheManager.class,
    com.gzc.just.play.last.war.centralserver.cache.CaffeineStatusCache.class,
    com.gzc.just.play.last.war.centralserver.cache.RedisStatusCache.class,
    com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager.class,
    com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig.class,
    com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService.class,
    com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager.class,
    com.gzc.just.play.last.war.centralserver.config.cs.CsSkillCfgManager.class,
    com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager.class,
    // common（含 RedisGateTokenService 条件 bean；同名 InventoryManager/QuestManager 无 @Bean 落点）
    com.gzc.just.play.last.war.common.auth.InMemoryGateTokenService.class,
    com.gzc.just.play.last.war.common.auth.RedisGateTokenService.class,
    com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec.class,
    com.gzc.just.play.last.war.common.connection.SharedServerConnectionEventLoopGroup.class,
    com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution.class,
    com.gzc.just.play.last.war.common.heartbeat.GsToCsHeartbeatHandler.class,
    com.gzc.just.play.last.war.common.heartbeat.GsToSsHeartbeatHandler.class,
    com.gzc.just.play.last.war.common.heartbeat.SsToCsHeartbeatHandler.class,
    com.gzc.just.play.last.war.common.inventory.InventoryManager.class,
    com.gzc.just.play.last.war.common.quest.QuestManager.class,
    com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery.class,
    com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry.class,
    com.gzc.just.play.last.war.common.service.GameService.class,
    com.gzc.just.play.last.war.common.service.MessageService.class,
    com.gzc.just.play.last.war.common.service.ServerRegistryService.class,
    // scene-server（含 2 个 @Profile("!test") 条件 bean）
    com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig.class,
    com.gzc.just.play.last.war.sceneserver.connection.SceneCfgSyncService.class,
    com.gzc.just.play.last.war.sceneserver.connection.SceneServerConnector.class
})
public class AllInOneImportConfiguration {
}
