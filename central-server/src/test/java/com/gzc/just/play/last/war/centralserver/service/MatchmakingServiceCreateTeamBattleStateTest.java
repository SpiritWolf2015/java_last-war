package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Map;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 建队入口以 {@link com.gzc.just.play.last.war.centralserver.user.UserBattleInfo} 为判据的回归测试
 * （对应 C++ `OnMsgFromGC_AskCreateMatchTeam` 的 `GetBattleType() != eBattleType_Free` 拒绝分支）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MatchmakingService：建队入口的战斗状态判据")
class MatchmakingServiceCreateTeamBattleStateTest {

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

    @Test
    @DisplayName("已处于 Match + Wait 的玩家重复建队被拒绝")
    void duplicateCreateRejectedByBattleType() {
        MatchmakingService service = new MatchmakingService();
        setField(service, "userStatusService", userStatusService);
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
        Map<Integer, MatchTeam> teamMap = matchMgr.getAllTeamMap();
        assertEquals(1, teamMap.size(), "首次建队应成功");
        assertEquals(BattleType.Match, user.getBattleInfo().getBattleType());
        assertEquals(BattleState.Wait, user.getBattleInfo().getBattleState());

        service.handleCreateMatchTeam(77, request, gateCtx);
        assertEquals(1, teamMap.size(), "重复建队应被拒绝");
    }
}
