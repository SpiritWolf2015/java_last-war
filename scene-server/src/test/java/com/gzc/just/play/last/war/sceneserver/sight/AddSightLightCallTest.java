package com.gzc.just.play.last.war.sceneserver.sight;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;

/**
 * 测试 addSightLight / removeSightLight 调用链（对齐 C++ CSSBattle::AddSightLight / RemoveSightLight）。
 *
 * 对应 change：`add-sight-light-call`
 * 日期：2026-06-03
 */
public class AddSightLightCallTest {

    private SightSystem sightSystem;

    private BattleSession mockSession;

    private BattleCapabilityBundle mockBundle;

    @BeforeEach
    void setUp() {
        mockSession = mock(BattleSession.class);
        mockBundle = mock(BattleCapabilityBundle.class);
        sightSystem = new SightSystem(mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());
        // 通过反射获取 cssSightMgr 实例（用于验证）
        // 注意：这里简化，实际测试中可能需要调整访问权限
    }

    @Test
    @DisplayName("Test 1: addSightLight 正常注册光源到阵营 sight")
    void testAddSightLight() {
        // 创建 mock 的 ISSightLight 和 ISSightObject
        ISSightLight light = mock(ISSightLight.class);
        ISSightObject asSightObj = mock(ISSightObject.class);
        GameObjectCamp camp = GameObjectCamp.CAMP_1; // 假设 CAMP_1 存在

        // 调用 addSightLight
        assertDoesNotThrow(() -> sightSystem.addSightLight(light, asSightObj, camp));

        // 验证：阵营 sight 已创建（通过 getSightByCamp 验证）
        CssSight sight = sightSystem.getSightByCamp(camp, false, false);
        assertNotNull(sight, "阵营 sight 应已创建");

        // 验证：光源已添加到 sight 的 lightSet
        assertTrue(sight.getLightSet().contains(light), "光源应已添加到阵营 sight");
    }

    @Test
    @DisplayName("Test 2: removeSightLight 正常从阵营 sight 移除光源")
    void testRemoveSightLight() {
        // 先注册光源
        ISSightLight light = mock(ISSightLight.class);
        ISSightObject asSightObj = mock(ISSightObject.class);
        GameObjectCamp camp = GameObjectCamp.CAMP_1;

        sightSystem.addSightLight(light, asSightObj, camp);

        // 验证注册成功
        CssSight sight = sightSystem.getSightByCamp(camp, false, false);
        assertNotNull(sight);
        assertTrue(sight.getLightSet().contains(light));

        // 调用 removeSightLight
        assertDoesNotThrow(() -> sightSystem.removeSightLight(light, asSightObj, camp));

        // 验证：光源已从 sight 的 lightSet 移除
        assertFalse(sight.getLightSet().contains(light), "光源应已从阵营 sight 移除");
    }

    @Test
    @DisplayName("Test 3: addSightLight 当 light == null 时不抛出异常")
    void testAddSightLightWithNullLight() {
        ISSightObject asSightObj = mock(ISSightObject.class);
        GameObjectCamp camp = GameObjectCamp.CAMP_1;

        // 不应抛出异常
        assertDoesNotThrow(() -> sightSystem.addSightLight(null, asSightObj, camp));
    }

    @Test
    @DisplayName("Test 4: addSightLight 当 camp == null 时不抛出异常")
    void testAddSightLightWithNullCamp() {
        ISSightLight light = mock(ISSightLight.class);
        ISSightObject asSightObj = mock(ISSightObject.class);

        // 不应抛出异常
        assertDoesNotThrow(() -> sightSystem.addSightLight(light, asSightObj, null));
    }

    @Test
    @DisplayName("Test 5: removeSightLight 当阵营 sight 不存在时安全返回")
    void testRemoveSightLightWhenSightNotExists() {
        ISSightLight light = mock(ISSightLight.class);
        ISSightObject asSightObj = mock(ISSightObject.class);
        GameObjectCamp camp = GameObjectCamp.CAMP_2; // 使用未注册的阵营

        // 不应抛出异常（阵营 sight 不存在时安全返回）
        assertDoesNotThrow(() -> sightSystem.removeSightLight(light, asSightObj, camp));
    }

    @Test
    @DisplayName("Test 6: 多次 addSightLight 不会重复添加（Set 特性）")
    void testAddSightLightIdempotent() {
        ISSightLight light = mock(ISSightLight.class);
        ISSightObject asSightObj = mock(ISSightObject.class);
        GameObjectCamp camp = GameObjectCamp.CAMP_1;

        // 多次调用 addSightLight
        sightSystem.addSightLight(light, asSightObj, camp);
        sightSystem.addSightLight(light, asSightObj, camp);
        sightSystem.addSightLight(light, asSightObj, camp);

        // 验证：光源只添加一次
        CssSight sight = sightSystem.getSightByCamp(camp, false, false);
        assertEquals(1, sight.getLightSet().size(), "光源应只添加一次（Set 特性）");
    }

    @Test
    @DisplayName("Test 7: onUnitRegistered 对齐 C++ AddSightLight 逻辑")
    void testOnUnitRegisteredAlignsWithCpp() {
        // 创建 mock GameUnit 并正确 stub UnitRegistry，使 getLightDistance() > 0
        GameUnit mockUnit = mock(GameUnit.class);
        when(mockUnit.getObjectId()).thenReturn(1001L);
        when(mockUnit.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(mockUnit.isDead()).thenReturn(false);
        when(mockUnit.isVisible()).thenReturn(true);
        when(mockUnit.getVisibilityRange()).thenReturn(3500L); // > 0，使 getLightDistance 返回 > 0

        // 打桩 session.getUnitRegistry() 使 resolveUnit 能找到 unit
        UnitRegistry mockRegistry = mock(UnitRegistry.class);
        java.util.Map<Long, GameUnit> unitsMap =
            new HashMap<>();
        unitsMap.put(1001L, mockUnit);
        when(mockRegistry.getUnitsMap()).thenReturn(unitsMap);
        when(mockSession.getUnitRegistry()).thenReturn(mockRegistry);

        // 重新创建 SightSystem（使 sightContext 持有更新后的 session）
        sightSystem = new SightSystem(mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        // 调用 onUnitRegistered
        assertDoesNotThrow(() -> sightSystem.onUnitRegistered(mockUnit));

        // 验证：阵营 sight 已创建
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertNotNull(sight, "onUnitRegistered 应创建阵营 sight");
    }

    @Test
    @DisplayName("Test 8: onUnitRemoved 对齐 C++ RemoveSightLight 逻辑")
    void testOnUnitRemovedAlignsWithCpp() {
        // 创建 mock GameUnit 并正确 stub UnitRegistry
        GameUnit mockUnit = mock(GameUnit.class);
        when(mockUnit.getObjectId()).thenReturn(1001L);
        when(mockUnit.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(mockUnit.isDead()).thenReturn(false);
        when(mockUnit.isVisible()).thenReturn(true);
        when(mockUnit.getVisibilityRange()).thenReturn(3500L);

        // 打桩 session.getUnitRegistry()
        UnitRegistry mockRegistry = mock(UnitRegistry.class);
        java.util.Map<Long, GameUnit> unitsMap2 =
            new HashMap<>();
        unitsMap2.put(1001L, mockUnit);
        when(mockRegistry.getUnitsMap()).thenReturn(unitsMap2);
        when(mockSession.getUnitRegistry()).thenReturn(mockRegistry);

        // 重新创建 SightSystem（使 sightContext 持有更新后的 session）
        sightSystem = new SightSystem(mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());

        // 先注册单位
        sightSystem.onUnitRegistered(mockUnit);

        // 验证注册成功
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertNotNull(sight);

        // 调用 onUnitRemoved
        assertDoesNotThrow(() -> sightSystem.onUnitRemoved(1001L));

        // 验证：单位已从 sightRegistryCenter 注销
        // 注意：这里需要验证 sightRegistryCenter 的状态
    }

    @Test
    @DisplayName("Test 9: 不同阵营的单位注册到不同的 sight")
    void testDifferentCampsUseDifferentSights() {
        // 注册 CAMP_1 的单位
        ISSightLight light1 = mock(ISSightLight.class);
        ISSightObject obj1 = mock(ISSightObject.class);
        sightSystem.addSightLight(light1, obj1, GameObjectCamp.CAMP_1);

        // 注册 CAMP_2 的单位
        ISSightLight light2 = mock(ISSightLight.class);
        ISSightObject obj2 = mock(ISSightObject.class);
        sightSystem.addSightLight(light2, obj2, GameObjectCamp.CAMP_2);

        // 验证：两个阵营使用不同的 sight
        CssSight sight1 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        CssSight sight2 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, false, false);
        assertNotSame(sight1, sight2, "不同阵营应使用不同的 sight");
    }

    @Test
    @DisplayName("Test 10: 同一阵营的多个单位共享同一个 sight")
    void testSameCampSharesSameSight() {
        // 注册 CAMP_1 的第一个单位
        ISSightLight light1 = mock(ISSightLight.class);
        ISSightObject obj1 = mock(ISSightObject.class);
        sightSystem.addSightLight(light1, obj1, GameObjectCamp.CAMP_1);
        CssSight sight1 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);

        // 注册 CAMP_1 的第二个单位
        ISSightLight light2 = mock(ISSightLight.class);
        ISSightObject obj2 = mock(ISSightObject.class);
        sightSystem.addSightLight(light2, obj2, GameObjectCamp.CAMP_1);
        CssSight sight2 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);

        // 验证：同一阵营共享同一个 sight
        assertSame(sight1, sight2, "同一阵营应共享同一个 sight");
    }
}
