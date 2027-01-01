package com.gzc.just.play.last.war.sceneserver.battle.finish;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcTypeConfigStub;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * 战斗结束规则判定（对齐 C++ CheckBattleFinish / CheckPlayTimeout）。
 */
@ExtendWith(MockitoExtension.class)
class BattleFinishRulesServiceTest {

    private static final int MAP_ID = 1001;

    private static final long BATTLE_ID = 4242L;

    /** 静态建筑 objguid 就是配置的 objIdx，见 BattleRuntimeContext#nextStaticNpcObjGuid */
    private static final long BASE_OBJ_GUID = 1L;

    private static final long TOWER_OBJ_GUID = 4L;

    private BattleFinishRulesService rules;

    private BattleSession session;

    @BeforeEach
    void setUp() {
                rules = new BattleFinishRulesService(new MapBaseConfigManager(),
            new BattleFinishProtectConfig(), BattleUserInfoServices.SERVICE, new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                    new ProcessGameObjectCampQueryDao());
        session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        lenient().when(session.getCapabilityBundle().getBattleId()).thenReturn(BATTLE_ID);
        lenient().when(session.getCapabilityBundle().getMapId()).thenReturn(MAP_ID);
    }

    @Test
    @DisplayName("基地被摧毁：应结束且胜者 = 摧毁者阵营")
    void baseDestroyed_shouldFinishWithKillerCamp() {
        NPC base = mock(NPC.class);
        NpcTypeConfigStub.stubBaseBuilding(base);
        when(base.getObjectId()).thenReturn(BASE_OBJ_GUID);
        Hero killer = mock(Hero.class);
        when(killer.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertEquals(2, rules.checkBaseDestroyed(session.getCapabilityBundle(), base, killer));
    }

    @Test
    @DisplayName("非基地建筑被摧毁（炮塔）：不应结束")
    void nonBaseBuildingDestroyed_shouldNotFinish() {
        NPC tower = mock(NPC.class);
        Hero killer = mock(Hero.class);
        lenient().when(killer.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertEquals(0, rules.checkBaseDestroyed(session.getCapabilityBundle(), tower, killer));
    }

    @Test
    @DisplayName("子类型是基地但 SS_MapBaseConfig 未登记该 objIdx：不应结束（对齐 C++ pathId>0 门槛）")
    void baseNotRegisteredInMapBaseConfig_shouldNotFinish() {
        NPC unknownBase = mock(NPC.class);
        NpcTypeConfigStub.stubBaseBuilding(unknownBase);
        when(unknownBase.getObjectId()).thenReturn(999L);
        Hero killer = mock(Hero.class);
        lenient().when(killer.getCamp()).thenReturn(GameObjectCamp.CAMP_2);

        assertEquals(0,
            rules.checkBaseDestroyed(session.getCapabilityBundle(), unknownBase, killer));
    }

    @Test
    @DisplayName("全员离线：保护期内不结束，超过保护窗才结束（含 10s 节流）")
    void allOffline_shouldFinishOnlyAfterProtectWindow() {
        BattleInfo battle = battleWithOfflineUsers(true);
        long t0 = 1_000_000L;

        // 第一次调用只记录检查时刻（对齐 C++ m_tLastCheckPlayTimeout 初始化）
        assertFalse(rules.checkAllOfflineTimeout(battle, t0));
        // 节流窗口内不做检查
        assertFalse(rules.checkAllOfflineTimeout(battle, t0 + 1_000L));
        // 第一次真正检查：全员离线 → 置位 deadline = now + 6s，此刻尚未超窗
        assertFalse(rules.checkAllOfflineTimeout(battle, t0 + 10_000L));
        // 再过一个节流周期：now > deadline → 结束（C++ 真实收尾 6~16s）
        assertTrue(rules.checkAllOfflineTimeout(battle, t0 + 20_000L));
        assertTrue(rules.isAllUsersOffline(battle));
    }

    @Test
    @DisplayName("有人在线：不应结束，且保护 deadline 被清零")
    void someoneOnline_shouldNotFinish() {
        BattleInfo battle = battleWithOfflineUsers(false);
        long t0 = 1_000_000L;

        assertFalse(rules.checkAllOfflineTimeout(battle, t0));
        assertFalse(rules.checkAllOfflineTimeout(battle, t0 + 10_000L));
        assertFalse(rules.isAllUsersOffline(battle));
    }

    @Test
    @DisplayName("旁观者不计入在线：只剩 OB 时仍算全员离线")
    void observerOnly_shouldCountAsAllOffline() {
        BattleInfo battle = new BattleInfo();
        BattleUserInfo observer = new BattleUserInfo();
        observer.setUserId(1001L);
        BattleUserInfoServices.SERVICE.setIsObserver(observer, true);
        observer.setOffline(false);
        battle.getPlayerInfos().put(1001L, observer);

        assertTrue(rules.isAllUsersOffline(battle));
    }

    @Test
    @DisplayName("clear 后重新计时：不应沿用上一场的离线 deadline")
    void reset_shouldResetOfflineState() {
        BattleInfo battle = battleWithOfflineUsers(true);
        long t0 = 1_000_000L;
        assertFalse(rules.checkAllOfflineTimeout(battle, t0));
        assertFalse(rules.checkAllOfflineTimeout(battle, t0 + 10_000L));
        assertTrue(rules.checkAllOfflineTimeout(battle, t0 + 20_000L));

        // reset 后重新计时：deadline 被清，下一轮又要重新置位
        rules.reset();
        assertFalse(rules.checkAllOfflineTimeout(battle, t0 + 30_000L));
    }

    private static BattleInfo battleWithOfflineUsers(boolean offline) {
        BattleInfo battle = new BattleInfo();
        BattleUserInfo user = new BattleUserInfo();
        user.setUserId(1001L);
        BattleUserInfoServices.SERVICE.setIsObserver(user, false);
        user.setOffline(offline);
        battle.getPlayerInfos().put(1001L, user);
        return battle;
    }
}
