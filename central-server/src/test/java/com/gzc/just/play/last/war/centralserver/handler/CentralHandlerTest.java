package com.gzc.just.play.last.war.centralserver.handler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.Attribute;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.message.handler.GuildHandler;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;

/** central 侧 handler 的形态锁定（场景 C1.1），handler 均为示例/占位实现。 */
class CentralHandlerTest {

    /** 四个 handler 的消息 ID / 名称 / 日志器契约。 */
    @Test
    void shouldExposeHandlerContracts() {
        UserMessageHandler userHandler = new UserMessageHandler();
        RankingHandler rankingHandler = new RankingHandler();
        ServerStatusHandler statusHandler = new ServerStatusHandler();
        ReportGCMsgHandler reportHandler = new ReportGCMsgHandler();

        assertEquals(3002, userHandler.getMessageId());
        assertEquals(3004, rankingHandler.getMessageId());
        assertEquals(3001, statusHandler.getMessageId());
        assertEquals("UserMessageHandler", userHandler.getName());
        assertEquals("RankingHandler", rankingHandler.getName());
        assertEquals("ServerStatusHandler", statusHandler.getName());
        assertEquals("ReportGCMsgHandler", reportHandler.getName());
        assertNotNull(userHandler.getLogger());
        assertNotNull(rankingHandler.getLogger());
        assertNotNull(statusHandler.getLogger());
        assertNotNull(reportHandler.getLogger());
    }

    /** 用户信息与排行榜 handler 覆盖已登录 / 未登录上下文。 */
    @Test
    void shouldHandleUserAndRanking() {
        UserMessageHandler userHandler = new UserMessageHandler();
        userHandler.configure(mock(UserStatusService.class));
        RankingHandler rankingHandler = new RankingHandler();
        rankingHandler.configure(new RankingService());
        // 测试夹具：命令体在当前线程立即执行，模拟全局 actor 消费命令
        DispatchCommandSink immediateCommandSink = (route, command) -> command.run();
        userHandler.configureCommandSink(immediateCommandSink);
        rankingHandler.configureCommandSink(immediateCommandSink);

        for (Long playerId : new Long[] {null, 1L}) {
            assertDoesNotThrow(() -> userHandler.handle(null, context(playerId)));
            assertDoesNotThrow(() -> rankingHandler.handle(null, context(playerId)));
        }
    }

    /** 服务器状态 handler 组装并输出状态内容。 */
    @Test
    void shouldHandleServerStatus() {
        ServerStatusHandler handler = new ServerStatusHandler();
        handler.configure(new ServerStatusService());
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 公会消息 handler 的五种 action、成员子动作与未知 action。 */
    @Test
    void shouldHandleGuildActions() {
        GuildManager guildManager = mock(GuildManager.class);
        when(guildManager.createGuild(anyLong(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));
        when(guildManager.joinGuild(anyLong(), anyLong())).thenReturn(CompletableFuture.completedFuture(true));
        when(guildManager.leaveGuild(anyLong())).thenReturn(CompletableFuture.completedFuture(true));
        when(guildManager.upgradeGuild(anyLong())).thenReturn(CompletableFuture.completedFuture(true));
        GuildHandler handler = new GuildHandler(guildManager, new ObjectMapper());

        assertDoesNotThrow(() -> handler.handle(1L,
            Map.of("action", "create_guild", "guildName", "guild", "guildDesc", "desc")));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "join_guild", "guildId", 2)));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "leave_guild")));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "guild_upgrade")));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "guild_member_action",
            "memberAction", "promote", "targetPlayerId", 3)));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "guild_member_action",
            "memberAction", "demote", "targetPlayerId", 3)));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "guild_member_action",
            "memberAction", "kick", "targetPlayerId", 3)));
        assertDoesNotThrow(() -> handler.handle(1L, Map.of("action", "unknown")));
    }

    /** 构造带 playerId 属性的 Netty 上下文。 */
    private static ChannelHandlerContext context(Long playerId) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        @SuppressWarnings("unchecked")
        Attribute<Long> attribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        doReturn(attribute).when(channel).attr(any());
        when(attribute.get()).thenReturn(playerId);
        return ctx;
    }
}
