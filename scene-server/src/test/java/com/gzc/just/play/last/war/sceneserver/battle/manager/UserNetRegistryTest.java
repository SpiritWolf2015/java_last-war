package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;

@DisplayName("UserNetRegistry：用户网络索引")
class UserNetRegistryTest {

    @Test
    @DisplayName("应支持 guid/netInfo 双向索引与更新覆盖")
    void shouldMaintainBidirectionalIndex() {
        UserNetRegistry registry = new UserNetRegistry();

        registry.updateUserNetInfo(1001L, 11, 101);
        assertEquals(1001L, registry.resolveGuidByNetInfo(11, 101));
        assertEquals(11, registry.getUserGateServerId(1001L));
        assertEquals(101, registry.getUserGcNetId(1001L));

        // 同 guid 更新 netInfo 后，旧反向索引应被清理
        registry.updateUserNetInfo(1001L, 12, 102);
        assertNull(registry.resolveGuidByNetInfo(11, 101));
        assertEquals(1001L, registry.resolveGuidByNetInfo(12, 102));
    }

    @Test
    @DisplayName("clearUserNetInfo 应移除双向索引")
    void clearShouldRemoveBothDirections() {
        UserNetRegistry registry = new UserNetRegistry();

        registry.updateUserNetInfo(2002L, 21, 201);
        registry.clearUserNetInfo(2002L);

        assertNull(registry.queryUserNetSnapshot(2002L));
        assertNull(registry.resolveGuidByNetInfo(21, 201));
        assertEquals(0, registry.getTrackedNetUserCount());
    }
}
