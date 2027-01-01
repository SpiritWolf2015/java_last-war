package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;

@DisplayName("BattleSessionRegistry：索引壳层")
class BattleSessionRegistryTest {

    @Test
    @DisplayName("应支持 battle 注册、用户绑定与反注册")
    void shouldRegisterBindAndUnregisterBattle() {
        BattleSessionRegistry registry = new BattleSessionRegistry(BattleInfoServices.SERVICE);
        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9301L);
        BattleSession session = BattleSessions.create(9301L, "registry-battle");

        registry.registerBattle(9301L, battleInfo, session);
        registry.bindUserToBattle(101L, 9301L);

        assertSame(session, registry.getBattleSession(9301L));
        assertSame(battleInfo, registry.getBattleInfo(9301L));
        assertSame(session, registry.getUserBattleSession(101L));
        assertSame(battleInfo, registry.getUserBattleInfo(101L));

        assertEquals(9301L, registry.unbindUserFromBattle(101L));
        assertNull(registry.getBattleIdByUser(101L));

        registry.unregisterBattle(9301L);
        assertNull(registry.getBattleSession(9301L));
        assertNull(registry.getBattleInfo(9301L));
    }
}
