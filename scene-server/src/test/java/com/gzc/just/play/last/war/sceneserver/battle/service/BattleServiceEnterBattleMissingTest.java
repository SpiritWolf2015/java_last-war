package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * 对齐 C++ CSSBattleMgr::OnMsgFromGC_AskEnterBattle（SSBattleMgr_GCMsg.cpp:51-57）：
 * 战斗不存在时 SHALL 判定为无效战斗 ID，SHALL NOT 就地创建占位战斗。
 */
@DisplayName("BattleService：EnterBattle 战斗缺失时不建占位战斗")
class BattleServiceEnterBattleMissingTest {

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
    @DisplayName("battleId 不存在时应返回空且不创建任何战斗")
    void missingBattleShouldNotCreatePlaceholder() {
        BattleService svc = new BattleService();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        when(mgr.getBattleInfo(anyLong())).thenReturn(null);
        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());

        assertNull(svc.findBattleForEnter(9901L, 555L), "战斗缺失时 SHALL 返回空");
        verify(mgr, never()).createBattleWithId(anyLong(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("battleId 存在时返回既有战斗")
    void existingBattleShouldBeReturned() {
        BattleService svc = new BattleService();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        BattleInfo existing = new BattleInfo();
        existing.setBattleId(9902L);
        when(mgr.getBattleInfo(9902L)).thenReturn(existing);
        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);

        assertSame(existing, svc.findBattleForEnter(9902L, 555L), "既有战斗 SHALL 直接返回");
    }
}
