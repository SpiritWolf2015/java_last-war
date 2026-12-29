package com.gzc.just.play.last.war.centralserver.config;

import javax.inject.Named;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService;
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
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.CentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.AiRobotIdentityService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;

/**
 * 中心服进程级业务对象的编译期子图：运行期仓储接口 / 缓存接口与配置值经
 * {@code @BindsInstance} 提供，10 个 {@code ProcessService} 由 {@code @Inject} 构造器构造，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface CentralBusinessComponent {

    /** 获取由图构造的 AiRobotIdentityService。 */
    AiRobotIdentityService aiRobotIdentityService();

    /** 获取由图构造的 AsyncPersistenceManager。 */
    AsyncPersistenceManager asyncPersistenceManager();

    /** 获取由图构造的 CsCfgFanoutService。 */
    CsCfgFanoutService csCfgFanoutService();

    /** 获取由图构造的 GuildManager。 */
    GuildManager guildManager();

    /** 获取由图构造的 HeroOwnershipService。 */
    HeroOwnershipService heroOwnershipService();

    /** 获取由图构造的 InventoryManager。 */
    InventoryManager inventoryManager();

    /** 获取由图构造的 MatchAiFillWaitConfig。 */
    MatchAiFillWaitConfig matchAiFillWaitConfig();

    /** 获取由图构造的 MatchMgr。 */
    MatchMgr matchMgr();

    /** 获取由图构造的 QuestManager。 */
    QuestManager questManager();

    /** 获取由图构造的 UserStatusService。 */
    UserStatusService userStatusService();

    /** 构建器：运行期仓储 / 缓存接口与配置值由唯一装配点提供。 */
    @Component.Builder
    interface Builder {

        /** 绑定状态仓储接口。 */
        @BindsInstance
        Builder statusRepository(StatusRepository statusRepository);

        /** 绑定状态缓存接口。 */
        @BindsInstance
        Builder statusCache(StatusCache statusCache);

        /** 绑定玩家英雄仓储接口。 */
        @BindsInstance
        Builder userHeroRepository(UserHeroRepository userHeroRepository);

        /** 绑定公会仓储接口。 */
        @BindsInstance
        Builder guildRepository(GuildRepository guildRepository);

        /** 绑定公会成员仓储接口。 */
        @BindsInstance
        Builder guildMemberRepository(GuildMemberRepository guildMemberRepository);

        /** 绑定中心服玩家仓储接口。 */
        @BindsInstance
        Builder playerRepository(CentralPlayerRepository playerRepository);

        /** 绑定背包仓储接口。 */
        @BindsInstance
        Builder inventoryRepository(InventoryRepository inventoryRepository);

        /** 绑定物品堆仓储接口。 */
        @BindsInstance
        Builder itemStackRepository(ItemStackRepository itemStackRepository);

        /** 绑定物品仓储接口。 */
        @BindsInstance
        Builder itemRepository(ItemRepository itemRepository);

        /** 绑定任务仓储接口。 */
        @BindsInstance
        Builder questRepository(QuestRepository questRepository);

        /** 绑定任务进度仓储接口。 */
        @BindsInstance
        Builder questProgressRepository(QuestProgressRepository questProgressRepository);

        /** 绑定兜底英雄 id 列表配置值。 */
        @BindsInstance
        Builder fallbackHeroIds(String fallbackHeroIds);

        /** 绑定 AI 补位等待区间下界。 */
        @BindsInstance
        Builder aiFillWaitMinSeconds(@Named("aiFillWaitMinSeconds") int minSeconds);

        /** 绑定 AI 补位等待区间上界。 */
        @BindsInstance
        Builder aiFillWaitMaxSeconds(@Named("aiFillWaitMaxSeconds") int maxSeconds);

        /** 构建编译期子图。 */
        CentralBusinessComponent build();
    }

    /**
     * 按运行期仓储接口与配置值创建子图，供启动壳转发。
     *
     * @param statusRepository 状态仓储接口
     * @param statusCache 状态缓存接口
     * @param userHeroRepository 玩家英雄仓储接口
     * @param guildRepository 公会仓储接口
     * @param guildMemberRepository 公会成员仓储接口
     * @param playerRepository 中心服玩家仓储接口
     * @param inventoryRepository 背包仓储接口
     * @param itemStackRepository 物品堆仓储接口
     * @param itemRepository 物品仓储接口
     * @param questRepository 任务仓储接口
     * @param questProgressRepository 任务进度仓储接口
     * @param fallbackHeroIds 兜底英雄 id 列表配置值
     * @param minSeconds AI 补位等待区间下界
     * @param maxSeconds AI 补位等待区间上界
     * @return 编译期子图
     */
    static CentralBusinessComponent create(StatusRepository statusRepository, StatusCache statusCache,
        UserHeroRepository userHeroRepository, GuildRepository guildRepository,
        GuildMemberRepository guildMemberRepository, CentralPlayerRepository playerRepository,
        InventoryRepository inventoryRepository, ItemStackRepository itemStackRepository,
        ItemRepository itemRepository, QuestRepository questRepository,
        QuestProgressRepository questProgressRepository, String fallbackHeroIds,
        int minSeconds, int maxSeconds) {
        return DaggerCentralBusinessComponent.builder()
            .statusRepository(statusRepository)
            .statusCache(statusCache)
            .userHeroRepository(userHeroRepository)
            .guildRepository(guildRepository)
            .guildMemberRepository(guildMemberRepository)
            .playerRepository(playerRepository)
            .inventoryRepository(inventoryRepository)
            .itemStackRepository(itemStackRepository)
            .itemRepository(itemRepository)
            .questRepository(questRepository)
            .questProgressRepository(questProgressRepository)
            .fallbackHeroIds(fallbackHeroIds)
            .aiFillWaitMinSeconds(minSeconds)
            .aiFillWaitMaxSeconds(maxSeconds)
            .build();
    }
}
