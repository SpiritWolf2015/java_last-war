package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;

/**
 * 测试 CssSight 独立类的核心方法（对齐 C++ CSSight 设计）。
 */
public class CssSightTest {

    private CssSight sight;

    @BeforeEach
    void setUp() {
        sight = new CssSight();
    }

    @Test
    void testConstructor() {
        // 验证初始状态
        assertFalse(sight.hasWatcher());
        assertEquals(SightType.DEFAULT, sight.getSightType());
        assertFalse(sight.isCampSight());
        assertEquals(0, sight.getSpecialGroup());
        assertNull(sight.getCamp());
        assertTrue(sight.getLightSet().isEmpty());
        assertTrue(sight.getWatchers().isEmpty());
    }

    @Test
    void testAddWatcherAndRemoveWatcher() {
        // 添加观察者
        sight.addWatcher(1001L);
        assertTrue(sight.hasWatcher());
        assertTrue(sight.getWatchers().containsKey(1001L));

        // 添加第二个观察者
        sight.addWatcher(1002L);
        assertEquals(2, sight.getWatchers().size());

        // 移除观察者
        sight.removeWatcher(1001L);
        assertFalse(sight.getWatchers().containsKey(1001L));
        assertTrue(sight.getWatchers().containsKey(1002L));
    }

    @Test
    void testAddSightLightAndRemoveSightLight() {
        // 创建模拟光源
        ISSightLight light1 = mock(ISSightLight.class);
        ISSightLight light2 = mock(ISSightLight.class);

        // 添加光源
        sight.addSightLight(light1);
        assertEquals(1, sight.getLightSet().size());
        assertTrue(sight.getLightSet().contains(light1));

        // 添加第二个光源
        sight.addSightLight(light2);
        assertEquals(2, sight.getLightSet().size());

        // 移除光源
        sight.removeSightLight(light1);
        assertEquals(1, sight.getLightSet().size());
        assertFalse(sight.getLightSet().contains(light1));
        assertTrue(sight.getLightSet().contains(light2));
    }

    @Test
    void testSetAndGetSightType() {
        // 设置视野类型为 OB
        sight.setSightType(SightType.OB);
        assertEquals(SightType.OB, sight.getSightType());

        // 设置视野类型为 DEFAULT
        sight.setSightType(SightType.DEFAULT);
        assertEquals(SightType.DEFAULT, sight.getSightType());
    }

    @Test
    void testSetAndGetCampSight() {
        // 设置为阵营视野
        sight.setCampSight(true);
        assertTrue(sight.isCampSight());

        // 设置为非阵营视野
        sight.setCampSight(false);
        assertFalse(sight.isCampSight());
    }

    @Test
    void testSetAndGetSpecialGroup() {
        // 设置专用分组 ID
        sight.setSpecialGroup(123);
        assertEquals(123, sight.getSpecialGroup());

        // 重置为 0
        sight.setSpecialGroup(0);
        assertEquals(0, sight.getSpecialGroup());
    }

    @Test
    void testSetAndGetCamp() {
        // 设置阵营
        GameObjectCamp camp = GameObjectCamp.CAMP_1;  // 假设有这个枚举值
        sight.setCamp(camp);
        assertEquals(camp, sight.getCamp());

        // 设置为 null
        sight.setCamp(null);
        assertNull(sight.getCamp());
    }

    @Test
    void testClear() {
        // 添加观察者和光源
        sight.addWatcher(1001L);
        sight.addSightLight(mock(ISSightLight.class));

        // 验证非空
        assertTrue(sight.hasWatcher());
        assertFalse(sight.getLightSet().isEmpty());

        // 清空
        sight.clear();

        // 验证已清空
        assertFalse(sight.hasWatcher());
        assertTrue(sight.getLightSet().isEmpty());
        assertTrue(sight.getWatchers().isEmpty());
    }

    @Test
    void testIsInSightWithDefaultType() {
        // 默认类型，无光源，应该返回 false
        ISSightObject obj = mock(ISSightObject.class);
        when(obj.getSightX(any())).thenReturn(10.0);
        when(obj.getSightZ(any())).thenReturn(20.0);

        SightContext ctx = mock(SightContext.class);

        assertFalse(sight.isInSight(ctx, obj));
    }

    @Test
    void testIsInSightWithOBType() {
        // OB 类型，应该返回 true（全视野）
        sight.setSightType(SightType.OB);

        ISSightObject obj = mock(ISSightObject.class);
        SightContext ctx = mock(SightContext.class);

        assertTrue(sight.isInSight(ctx, obj));
    }

    @Test
    void testIsInSightWithLight() {
        // 添加光源，光源能看到对象
        ISSightLight light = mock(ISSightLight.class);
        when(light.isInSight(anyDouble(), anyDouble(), any())).thenReturn(true);
        sight.addSightLight(light);

        ISSightObject obj = mock(ISSightObject.class);
        when(obj.getSightX(any())).thenReturn(10.0);
        when(obj.getSightZ(any())).thenReturn(20.0);

        SightContext ctx = mock(SightContext.class);

        // 先添加观察者（否则 isInSight 会返回 false）
        sight.addWatcher(1001L);

        assertTrue(sight.isInSight(ctx, obj));
    }

    @Test
    void testIsInSightWithLightOutOfRange() {
        // 添加光源，但对象超出视野范围
        ISSightLight light = mock(ISSightLight.class);
        when(light.isInSight(anyDouble(), anyDouble(), any())).thenReturn(false);
        sight.addSightLight(light);

        ISSightObject obj = mock(ISSightObject.class);
        when(obj.getSightX(any())).thenReturn(100.0);
        when(obj.getSightZ(any())).thenReturn(200.0);

        SightContext ctx = mock(SightContext.class);

        // 先添加观察者
        sight.addWatcher(1001L);

        assertFalse(sight.isInSight(ctx, obj));
    }
}
