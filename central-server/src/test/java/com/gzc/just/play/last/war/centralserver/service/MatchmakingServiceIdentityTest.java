package com.gzc.just.play.last.war.centralserver.service;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MatchmakingService：CreateBattle 身份链")
class MatchmakingServiceIdentityTest {

    @Mock
    private UserStatusService userStatusService;

    @Mock
    private ChannelHandlerContext gateCtx;

    @Mock
    private Channel channel;

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T getField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("handleCreateMatchTeam：应使用真实 userId 而不是 nsid 入队")
    void handleCreateMatchTeamShouldUseBoundUserId() {
        MatchmakingService service = new MatchmakingService();
        setField(service, "userStatusService", userStatusService);
        // 阶段 4 起走移植后的 CCSMatchMgr，需注入地图配置与匹配管理器
        MapLogicCfgManager cfgManager = new MapLogicCfgManager();
        cfgManager.loadMapLogicCfg();
        setField(service, "mapLogicCfgManager", cfgManager);
        MatchMgr matchMgr = new MatchMgr(cfgManager);
        setField(service, "matchMgr", matchMgr);

        User user = new User();
        user.setUserId(10001L);
        user.setUsername("alice");
        user.setNickname("CommanderAlice");
        user.setLevel(12);

        when(userStatusService.resolveUserIdByNsid(77)).thenReturn(10001L);
        when(userStatusService.getUserInfoObject(10001L)).thenReturn(user);
        when(gateCtx.channel()).thenReturn(channel);

        GCToCS.AskCreateMatchTeam request = GCToCS.AskCreateMatchTeam.newBuilder()
                .setMatchtype(2)
                .setMapid(1002)
                .build();

        service.handleCreateMatchTeam(77, request, gateCtx);

        // 移植后：队伍由 CCSMatchMgr 创建，身份信息落在 MatchTeam / MatchPlayer 上
        Map<Integer, MatchTeam> teamMap = matchMgr.getAllTeamMap();
        assertEquals(1, teamMap.size(), "应创建 1 支队伍");

        MatchTeam team = teamMap.values().iterator().next();
        assertEquals(EBattleMatchType.Nomal, team.getMatchType(), "matchType=2 应为普通对战");
        assertEquals(1002, team.getMapId());
        assertEquals(1, team.getPlayerCount());

        MatchPlayer player = team.getPlayers().get(0);
        assertEquals(10001L, player.getUserId(), "应使用绑定的真实 userId 入队，而不是 nsid");
        assertEquals("CommanderAlice", player.getNickname());
        assertEquals(12, player.getLevel());
    }
}
