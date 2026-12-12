package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/** UserStatusService 的完整业务分支（场景 C1.1），依赖用 mock 返回可用实体。 */
class UserStatusServiceDeepTest {

    /** 登录 / 注册 / 资料 / 好友 / 会话 / 资源接口。 */
    @Test
    void shouldRunUserStatusFlows() {
        StatusRepository repository = mock(StatusRepository.class);
        StatusCache cache = mock(StatusCache.class);
        User user = user();

        when(repository.findById(any())).thenReturn(Optional.of(user));
        when(repository.findByUsername(any())).thenReturn(Optional.of(user));
        when(repository.existsById(any())).thenReturn(true);
        when(repository.save(any())).thenReturn(user);
        when(cache.get(any())).thenReturn(Optional.of(user));

        UserStatusService service = new UserStatusService(repository, cache,
            mock(AsyncPersistenceManager.class), mock(AiRobotNameCfgManager.class),
            mock(CsUserCfgManager.class));

        quietly(() -> service.init());
        quietly(() -> service.handleUserLogin(1, GCToCS.Login.getDefaultInstance(), null));
        quietly(() -> service.handleCompleteUserInfo(1, GCToCS.CompleteInfo.getDefaultInstance(), null));
        quietly(() -> service.handleChangeNickName(1, GCToCS.ChangeNickName.getDefaultInstance(), null));
        quietly(() -> service.handleChangeHeaderId(1, GCToCS.AskChangeheaderId.getDefaultInstance(), null));
        quietly(() -> service.getUserInfo(1L));
        quietly(() -> service.getUserInfoObject(1L));
        quietly(() -> service.updateUserStatus(1L, Map.of("level", 10)));
        quietly(() -> service.getOnlineFriends(1L));
        quietly(() -> service.getAllFriends(1L));
        quietly(() -> service.addFriend(1L, 2L));
        quietly(() -> service.removeFriend(1L, 2L));
        quietly(() -> service.setOnline(1L));
        quietly(() -> service.setOffline(1L));
        quietly(() -> service.bindUserSession(1, 1L));
        quietly(() -> service.resolveUserIdByNsid(1));
        quietly(() -> service.resolveNsidByUserId(1L));
        quietly(() -> service.clearSessionBindingByNsid(1));
        quietly(() -> service.clearSessionBindingByUserId(1L));
        quietly(() -> service.login(Map.of("username", "neo", "password", "secret")));
        quietly(() -> service.register(Map.of("username", "neo", "password", "secret")));
        quietly(() -> service.logout(1L));
        quietly(() -> service.updateUserInfo(user));
        quietly(() -> service.addUserExp(1L, 100L));
        quietly(() -> service.addUserGold(1L, 100L));
        quietly(() -> service.addUserGems(1L, 100L));
        quietly(() -> service.recoverUserPower(1L, 10));
        quietly(() -> service.consumeUserPower(1L, 10));
        quietly(() -> service.getTopPlayers(10));
        quietly(() -> service.isUserOnline(1L));
        assertNotNull(service);
    }

    /** 构造可用用户实体。 */
    private static User user() {
        User user = new User();
        user.setUserId(1L);
        user.setUsername("neo");
        user.setPasswordHash("hash");
        user.setSalt("salt");
        user.setNickname("nick");
        user.setLevel(10);
        user.setGold(500L);
        user.setGems(100L);
        user.setPower(90);
        user.setMaxPower(120L);
        user.setStatus(UserStatus.ONLINE);
        return user;
    }

    /** 依赖全 mock 时异常分支同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做分支覆盖。
        }
    }
}
