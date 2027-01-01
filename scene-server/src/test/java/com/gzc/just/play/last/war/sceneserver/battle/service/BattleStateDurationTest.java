package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * 战前阶段（选英雄 / 选符文 / 加载）时长：默认值与 C++ `CSSBattle` 对齐，且可由配置覆盖。
 *
 * C++ 原件：`SceneServer/SSBattleMgr/SSBattle.h:145-147`
 * （c_tSelectHeroTime=60000 / c_tSelectRuneTime=10000 / c_tLoadTime=10000）。
 */
@DisplayName("战前阶段时长：默认对齐 C++、可由配置覆盖")
class BattleStateDurationTest {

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
    @DisplayName("默认三档对齐 C++：60 / 10 / 10 秒")
    void defaultDurationsAlignedWithCpp() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig();
        assertEquals(60_000L, cfg.getSelectHeroMillis(), "SELECT_HERO should be 60s (C++ c_tSelectHeroTime)");
        assertEquals(10_000L, cfg.getSelectRuneMillis(), "SELECT_RUNE should be 10s (C++ c_tSelectRuneTime)");
        assertEquals(10_000L, cfg.getLoadingMillis(), "LOADING should be 10s (C++ c_tLoadTime)");
    }

    @Test
    @DisplayName("默认总战前时长为 80 秒")
    void totalPreparationDuration() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig();
        long total = cfg.getSelectHeroMillis() + cfg.getSelectRuneMillis() + cfg.getLoadingMillis();
        assertEquals(80_000L, total, "60 + 10 + 10 = 80 秒");
    }

    @Test
    @DisplayName("所有阶段时长必须为正数")
    void allDurationsArePositive() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig(1, 1, 1);
        assertTrue(cfg.getSelectHeroMillis() > 0);
        assertTrue(cfg.getSelectRuneMillis() > 0);
        assertTrue(cfg.getLoadingMillis() > 0);
    }

    @Test
    @DisplayName("注入配置后阶段推进按配置值计算 deadline（加载 3 秒）")
    void battleServiceUsesConfiguredDurations() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig(1, 2, 3));
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(123L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() + 60_000L);

        long u1 = 101L;
        long u2 = 202L;
        for (long uid : new long[]{u1, u2}) {
            BattleUserInfo bu = new BattleUserInfo();
            bu.setBattleId(123L);
            bu.setUserId(uid);
            BattleUserInfoServices.SERVICE.setIsObserver(bu, false);
            battle.getPlayerInfos().put(uid, bu);
            when(mgr.getUserBattleInfo(uid)).thenReturn(battle);
            when(mgr.queryUserNetSnapshot(uid)).thenReturn(null);
        }

        long before = System.currentTimeMillis();
        svc.selectRunePage(u1, 1);
        svc.selectRunePage(u2, 2);

        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(battle), "全员选择后应推进到 LOADING");
        long loadingDuration = battle.getLoadingDeadline() - before;
        assertTrue(loadingDuration >= 3_000L && loadingDuration < 4_000L,
            "加载 deadline 应按配置的 3 秒计算，实际=" + loadingDuration);
    }
}
