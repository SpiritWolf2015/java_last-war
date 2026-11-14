package com.gzc.just.play.last.war.centralserver.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.character.service.CharacterService;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildRepository;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.hero.UserHeroRepository;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.inventory.repository.InventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemStackRepository;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.message.handler.GuildHandler;
import com.gzc.just.play.last.war.centralserver.quest.QuestBootstrap;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.CentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服 connection / quest 及散类的显式 bean 清单（8.2d-2-3 第四子批）。
 *
 * <p>bean 名沿用原 {@code @Component("central-...")} / {@code @Service("...")} 显式名，
 * SHALL NOT 改名；带参构造器的依赖由 {@code @Bean} 方法参数注入（含
 * {@code @Qualifier} 与 {@code @Value}），{@code @Autowired} 字段仍由 Spring 对
 * {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 */
@Configuration
public class CentralMiscConfiguration {

    /** 构造中心服连接组件，注入角色专属连接管理器。 */
    @Bean("central-centralServerConnector")
    public CentralServerConnector centralServerConnector(
        @Qualifier(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager) {
        return new CentralServerConnector(connectionManager);
    }

    /** 构造场景服注册表。 */
    @Bean("central-sceneServerRegistry")
    public SceneServerRegistry sceneServerRegistry() {
        return new SceneServerRegistry();
    }

    /** 构造任务启动器，注入任务仓储。 */
    @Bean
    public QuestBootstrap questBootstrap(QuestRepository questRepository) {
        return new QuestBootstrap(questRepository);
    }

    /** 构造任务管理器。 */
    @Bean("central-questManager")
    public QuestManager questManager(QuestRepository questRepository,
        QuestProgressRepository questProgressRepository, StatusRepository statusRepository,
        StatusCache statusCache) {
        return new QuestManager(questRepository, questProgressRepository, statusRepository, statusCache);
    }

    /** 构造角色服务。 */
    @Bean("central-characterService")
    public CharacterService characterService() {
        return new CharacterService();
    }

    /** 构造公会管理器。 */
    @Bean("central-guildManager")
    public GuildManager guildManager(GuildRepository guildRepository,
        GuildMemberRepository guildMemberRepository, CentralPlayerRepository playerRepository) {
        return new GuildManager(guildRepository, guildMemberRepository, playerRepository);
    }

    /** 构造英雄归属服务，含 {@code @Value} 回退英雄 ID 配置。 */
    @Bean
    public HeroOwnershipService heroOwnershipService(UserHeroRepository userHeroRepository,
        CsUserCfgManager userCfgManager, CsCfgManager csCfgManager,
        @Value("${central.hero.fallback-hero-ids:}") String fallbackHeroIds) {
        return new HeroOwnershipService(userHeroRepository, userCfgManager, csCfgManager, fallbackHeroIds);
    }

    /** 构造背包管理器。 */
    @Bean("central-inventoryManager")
    public InventoryManager inventoryManager(InventoryRepository inventoryRepository,
        ItemStackRepository itemStackRepository, ItemRepository itemRepository) {
        return new InventoryManager(inventoryRepository, itemStackRepository, itemRepository);
    }

    /** 构造匹配管理器，注入地图逻辑配置与 AI 填充等待配置。 */
    @Bean("matchMgr")
    public MatchMgr matchMgr(MapLogicCfgManager cfgManager, MatchAiFillWaitConfig aiFillWaitConfig) {
        return new MatchMgr(cfgManager, aiFillWaitConfig);
    }

    /** 构造公会消息处理器。 */
    @Bean("central-guildHandler")
    public GuildHandler guildHandler(GuildManager guildManager, ObjectMapper objectMapper) {
        return new GuildHandler(guildManager, objectMapper);
    }

    /** 构造异步持久化管理器，注入状态仓储。 */
    @Bean
    public AsyncPersistenceManager asyncPersistenceManager(StatusRepository statusRepository) {
        return new AsyncPersistenceManager(statusRepository);
    }
}
