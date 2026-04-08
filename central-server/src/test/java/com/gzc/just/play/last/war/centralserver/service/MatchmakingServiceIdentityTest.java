package com.gzc.just.play.last.war.centralserver.service;

import com.gzc.just.play.last.war.centralserver.user.model.User;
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

        Map<Long, MatchmakingService.PlayerQueueInfo> waitingPlayers = getField(service, "waitingPlayers");
        Map<Integer, Long> nsidToPlayerMap = getField(service, "nsidToPlayerMap");

        assertTrue(waitingPlayers.containsKey(10001L));
        assertFalse(waitingPlayers.containsKey(77L));
        assertEquals(10001L, nsidToPlayerMap.get(77));

        MatchmakingService.PlayerQueueInfo info = waitingPlayers.get(10001L);
        assertEquals(10001L, info.getPlayerId());
        assertEquals(77, info.getNsid());
        assertEquals("CommanderAlice", info.getPlayerName());
        assertEquals(12, info.getLevel());
        assertEquals(2, info.getMatchType());
        assertEquals(1002, info.getMapId());
    }
}
