package com.gzc.just.play.last.war.centralserver.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralProcessGraphEntry;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 中心服 图入口的显式 bean 清单（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本配置类的 {@code @Bean} 替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造器依赖由 {@code @Bean} 方法参数注入，字段上的 {@code @PostConstruct} / {@code @PreDestroy}
 * 仍由 Spring 对 {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 */
@Configuration
public class CentralGraphEntryConfiguration {

    /** 构造本服图入口。 */
    @Bean
    public CentralProcessGraphEntry centralProcessGraphEntry(CentralServerConfig config,
            @Qualifier(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
            MatchmakingService matchmakingService, BattleManager battleManager, GuildManager guildManager,
            InventoryManager inventoryManager, QuestManager questManager,
            List<SimpleMessageHandler> springHandlers) {
        return new CentralProcessGraphEntry(config, serverConnectionManager, matchmakingService, battleManager,
                guildManager, inventoryManager, questManager, springHandlers);
    }
}
