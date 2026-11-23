package com.gzc.just.play.last.war.centralserver.config;

import java.util.List;
import javax.inject.Named;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralProcessGraphEntry;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 中心服图入口的显式工厂（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本类的显式工厂方法替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 8 个构造参数由 {@code CentralRuntimeBootstrap} 显式传入（handler 集合先传空、
 * 由装配器显式构造处理器集合注册），图入口的初始化与关闭由启动壳显式调用，
 * SHALL NOT 引入第二装配入口。
 */
public class CentralGraphEntryConfiguration {

    /** 构造本服图入口。 */
    public CentralProcessGraphEntry centralProcessGraphEntry(CentralServerConfig config,
            @Named(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
            MatchmakingService matchmakingService, BattleManager battleManager, GuildManager guildManager,
            InventoryManager inventoryManager, QuestManager questManager,
            List<SimpleMessageHandler> springHandlers) {
        return new CentralProcessGraphEntry(config, serverConnectionManager, matchmakingService, battleManager,
                guildManager, inventoryManager, questManager, springHandlers);
    }
}
