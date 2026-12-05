package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserStatusService：nsid 身份链绑定")
class UserStatusServiceSessionBindingTest {

    @Mock
    private StatusRepository statusRepository;

    @Mock
    private StatusCache statusCache;

    @Mock
    private AsyncPersistenceManager asyncPersistenceManager;

    @Mock
    private ChannelHandlerContext gateCtx;

    @Mock
    private Channel channel;

    @Test
    @DisplayName("登录、补资料、登出应维护稳定的 nsid 到 userId 绑定")
    void loginCompleteInfoAndLogoutShouldMaintainSessionBinding() {
        UserStatusService service = new UserStatusService(statusRepository, statusCache, asyncPersistenceManager,
            new com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager(),
            new com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager());

        User user = new User();
        user.setUserId(10001L);
        user.setUsername("alice");
        user.setNickname("Alice");
        user.setLevel(9);
        user.setStatus(UserStatus.OFFLINE);
        user.setIsOnline(false);

        when(statusRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(statusCache.get(10001L)).thenReturn(Optional.of(user));
        when(gateCtx.channel()).thenReturn(channel);

        GCToCS.Login login = GCToCS.Login.newBuilder()
            .setName("alice")
            .setPlatform(1)
            .build();
        service.handleUserLogin(77, login, gateCtx);

        assertEquals(10001L, service.resolveUserIdByNsid(77));
        assertEquals(77, service.resolveNsidByUserId(10001L));

        GCToCS.CompleteInfo completeInfo = GCToCS.CompleteInfo.newBuilder()
            .setNickname("CommanderAlice")
            .setHeadid(9)
            .setSex(2)
            .build();
        service.handleCompleteUserInfo(77, completeInfo, gateCtx);

        assertEquals("CommanderAlice", user.getNickname());
        assertEquals(9, user.getHeadId());
        assertEquals(2, user.getGender());

        service.logout(10001L);

        assertNull(service.resolveUserIdByNsid(77));
        assertNull(service.resolveNsidByUserId(10001L));
        verify(asyncPersistenceManager, times(3)).submit(user);
    }
}
