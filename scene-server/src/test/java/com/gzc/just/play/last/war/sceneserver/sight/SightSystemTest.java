package com.gzc.just.play.last.war.sceneserver.sight;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 测试 SightSystem 的 getSightByCamp 方法（对齐 C++ CSSBattle::GetSightByCamp）。
 */
public class SightSystemTest {

    private SightSystem sightSystem;

    @BeforeEach
    void setUp() {
        BattleSession mockSession = mock(BattleSession.class);
        sightSystem = new SightSystem(mockSession);
    }

    @Test
    @DisplayName("4.2: 当阵营视野存在时，返回该阵营视野")
    void testGetSightByCamp_ExistingCamp_ReturnsExistingSight() {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);
        assertEquals(GameObjectCamp.CAMP_1, sight.getCamp());
        assertTrue(sight.isCampSight());

        // 再次获取同一阵营，应该返回同一个实例
        CssSight sameSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertSame(sight, sameSight);
    }

    @Test
    @DisplayName("4.3: 当阵营视野不存在且 ifAutoBuild=true 时，自动创建新阵营视野")
    void testGetSightByCamp_NotExistingCampAutoBuild_ReturnsNewSight() {
        // CAMP_2 尚未创建
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, true, false);
        assertNotNull(sight);
        assertEquals(GameObjectCamp.CAMP_2, sight.getCamp());
        assertTrue(sight.isCampSight());
        assertEquals(SightType.DEFAULT, sight.getSightType());  // 默认不是 OB
    }

    @Test
    @DisplayName("4.4: 当阵营视野不存在且 ifAutoBuild=false 时，返回 null")
    void testGetSightByCamp_NotExistingCampNoAutoBuild_ReturnsNull() {
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_3, false, false);
        assertNull(sight);
    }

    @Test
    @DisplayName("4.5: 当 ifOBSight=true 时，设置返回的 CssSight 类型为 SightType.OB")
    void testGetSightByCamp_IfOBSight_SetsOBType() {
        // 已存在的视野
        CssSight sight1 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, true);
        assertNotNull(sight1);
        assertEquals(SightType.OB, sight1.getSightType());

        // 新创建的视野
        CssSight sight2 = sightSystem.getSightByCamp(GameObjectCamp.CAMP_4, true, true);
        assertNotNull(sight2);
        assertEquals(SightType.OB, sight2.getSightType());
    }

    @Test
    @DisplayName("4.6: 当阵营为 ALL_ENEMY 时，不自动创建阵营视野")
    void testGetSightByCamp_AllEnemy_NoAutoBuild() {
        // ALL_ENEMY 时，即使 ifAutoBuild=true，也返回 null
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.ALL_ENEMY, true, false);
        assertNull(sight);
    }

    @Test
    @DisplayName("4.2 + 4.5: ifOBSight=true 对已有视野的设置")
    void testGetSightByCamp_ExistingCampIfOBSight_ModifiesType() {
        // 先创建（非 OB）
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_5, true, false);
        assertNotNull(sight);
        assertEquals(SightType.DEFAULT, sight.getSightType());

        // 再次获取，带 ifOBSight=true
        CssSight sameSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_5, false, true);
        assertSame(sight, sameSight);
        assertEquals(SightType.OB, sameSight.getSightType());
    }

    @Test
    @DisplayName("边界：camp 为 null 时返回 null")
    void testGetSightByCamp_NullCamp_ReturnsNull() {
        CssSight sight = sightSystem.getSightByCamp(null, true, false);
        assertNull(sight);
    }

    // ==================== removeSightByCamp 测试 ====================

    @Test
    @DisplayName("2.1: 当阵营视野存在时，移除该阵营视野")
    void testRemoveSightByCamp_WhenSightExists_shouldRemoveSight() {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);

        // 验证视野存在
        CssSight existingSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertSame(sight, existingSight);

        // 移除阵营视野
        sightSystem.removeSightByCamp(GameObjectCamp.CAMP_1);

        // 验证视野已被移除（再次获取时应返回 null，因为 ifAutoBuild=false）
        CssSight removedSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, false, false);
        assertNull(removedSight);
    }

    @Test
    @DisplayName("2.2: 当阵营视野不存在时，什么都不做（无异常）")
    void testRemoveSightByCamp_WhenSightNotExists_shouldDoNothing() {
        // CAMP_2 尚未创建，调用 removeSightByCamp 应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.removeSightByCamp(GameObjectCamp.CAMP_2));
    }

    @Test
    @DisplayName("2.3: 当阵营为 null 时，什么都不做（无异常）")
    void testRemoveSightByCamp_WhenCampIsNull_shouldDoNothing() {
        // camp 为 null，调用 removeSightByCamp 应该直接返回（无异常）
        assertDoesNotThrow(() -> sightSystem.removeSightByCamp(null));
    }

    // ==================== addUserToSight 测试 ====================

    @Test
    @DisplayName("3.1: 当阵营视野存在时，将玩家添加为观察者")
    void testAddUserToSight_WhenSightExists_shouldAddWatcher() throws Exception {
        // 先创建一个阵营视野
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_1, true, false);
        assertNotNull(sight);

        long playerGuid = 12345L;

        // 调用 addUserToSight
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_1, false);

        // 验证玩家被绑定到正确的阵营视野（通过 watcherSightOverrides）
        java.lang.reflect.Field field = SightSystem.class.getDeclaredField("watcherSightOverrides");
        field.setAccessible(true);
        java.util.concurrent.ConcurrentHashMap<Long, CssSight> overrides =
                (java.util.concurrent.ConcurrentHashMap<Long, CssSight>) field.get(sightSystem);
        assertEquals(sight, overrides.get(playerGuid));

        // 验证玩家被添加为观察者（通过 CssSight.watchers）
        java.lang.reflect.Field watchersField = CssSight.class.getDeclaredField("watchers");
        watchersField.setAccessible(true);
        java.util.Map<Long, Set<Long>> watchers =
                (java.util.Map<Long, Set<Long>>) watchersField.get(sight);
        assertTrue(watchers.containsKey(playerGuid));
    }

    @Test
    @DisplayName("3.2: 当阵营视野不存在时，自动创建并添加观察者")
    void testAddUserToSight_WhenSightNotExists_shouldCreateSightAndAddWatcher() throws Exception {
        long playerGuid = 12345L;

        // CAMP_2 尚未创建
        CssSight sightBefore = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, false, false);
        assertNull(sightBefore);

        // 调用 addUserToSight（会自动创建）
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_2, false);

        // 验证阵营视野已被创建
        CssSight createdSight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_2, false, false);
        assertNotNull(createdSight);

        // 验证玩家被绑定到该视野
        java.lang.reflect.Field field = SightSystem.class.getDeclaredField("watcherSightOverrides");
        field.setAccessible(true);
        java.util.concurrent.ConcurrentHashMap<Long, CssSight> overrides =
                (java.util.concurrent.ConcurrentHashMap<Long, CssSight>) field.get(sightSystem);
        assertEquals(createdSight, overrides.get(playerGuid));
    }

    @Test
    @DisplayName("3.3: 当阵营为 null 时，什么都不做（无异常）")
    void testAddUserToSight_WhenCampIsNull_shouldDoNothing() {
        long playerGuid = 12345L;

        // camp 为 null，应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.addUserToSight(playerGuid, null, false));
    }

    @Test
    @DisplayName("3.4: 当 playerGuid 无效时，什么都不做（无异常）")
    void testAddUserToSight_WhenPlayerGuidInvalid_shouldDoNothing() {
        // playerGuid <= 0，应该什么都不做（无异常）
        assertDoesNotThrow(() -> sightSystem.addUserToSight(0, GameObjectCamp.CAMP_1, false));
        assertDoesNotThrow(() -> sightSystem.addUserToSight(-1, GameObjectCamp.CAMP_1, false));
    }

    @Test
    @DisplayName("3.5: 当 ifOBSight=true 时，创建的视野类型为 SightType.OB")
    void testAddUserToSight_WhenIfOBSightTrue_setsOBType() {
        long playerGuid = 12345L;

        // 调用 addUserToSight 并设置 ifOBSight=true
        sightSystem.addUserToSight(playerGuid, GameObjectCamp.CAMP_3, true);

        // 验证阵营视野类型为 OB
        CssSight sight = sightSystem.getSightByCamp(GameObjectCamp.CAMP_3, false, false);
        assertNotNull(sight);
        assertEquals(SightType.OB, sight.getSightType());
    }
}
