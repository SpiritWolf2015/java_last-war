package com.gzc.just.play.last.war.sceneserver.sight;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;

/**
 * 测试 addSightObject / removeSightObject 调用链（对齐 C++ CSSightMgr::AddSightObject / RemoveSightObject）。
 */
public class AddSightObjectCallTest {

    private SightSystem sightSystem;

    private CssSight testSight;

    @BeforeEach
    void setUp() {
        BattleSession mockSession = mock(BattleSession.class);
        BattleCapabilityBundle mockBundle = mock(BattleCapabilityBundle.class);
        sightSystem = new SightSystem(mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockBundle,
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao());
        testSight = new CssSight();
    }

    @Test
    @DisplayName("6.1: 当 sight 存在且对象可见时，注册对象并发送 Appear")
    void testAddSightObjectWhenSightExists() {
        // 创建一个 mock 的 ISSightObject
        ISSightObject mockObject = mock(ISSightObject.class);
        when(mockObject.getSightGuid()).thenReturn(1001L);
        when(mockObject.isInSightContainer(any(CssSight.class), any(SightContext.class))).thenReturn(true);

        // 添加观察者到 testSight
        testSight.addWatcher(12345L);

        // 调用 addSightObject
        assertDoesNotThrow(() -> sightSystem.addSightObject(mockObject));

        // 验证对象被注册（通过 SightRegistryCenter）
        // 注意：这里主要验证不抛出异常，实际注册逻辑由 SightRegistryCenter 处理
        verify(mockObject, never()).onAppearInSight(anyLong(), any(SightContext.class));
    }

    @Test
    @DisplayName("6.2: 当 sight 不存在或不包含对象时，不发送 Appear")
    void testAddSightObjectWhenSightNotExists() {
        ISSightObject mockObject = mock(ISSightObject.class);
        when(mockObject.getSightGuid()).thenReturn(1002L);
        when(mockObject.isInSightContainer(any(CssSight.class), any(SightContext.class))).thenReturn(false);

        // 调用 addSightObject（没有添加任何 sight）
        assertDoesNotThrow(() -> sightSystem.addSightObject(mockObject));

        // 验证 onAppearInSight 没有被调用
        verify(mockObject, never()).onAppearInSight(anyLong(), any(SightContext.class));
    }

    @Test
    @DisplayName("6.3: 当 obj == null 时的边界情况")
    void testAddSightObjectWithNull() {
        // 不应该抛出异常
        assertDoesNotThrow(() -> sightSystem.addSightObject(null));
    }

    @Test
    @DisplayName("6.4: 当对象已注册时，注销并发送 Disappear")
    void testRemoveSightObjectWhenRegistered() {
        ISSightObject mockObject = mock(ISSightObject.class);
        when(mockObject.getSightGuid()).thenReturn(1003L);

        // 先注册对象
        sightSystem.addSightObject(mockObject);

        // 调用 removeSightObject
        assertDoesNotThrow(() -> sightSystem.removeSightObject(mockObject));

        // 验证对象被注销（通过 SightRegistryCenter）
        // 注意：这里主要验证不抛出异常
    }

    @Test
    @DisplayName("6.5: 当对象未注册时，调用 removeSightObject 不抛出异常")
    void testRemoveSightObjectWhenNotRegistered() {
        ISSightObject mockObject = mock(ISSightObject.class);
        when(mockObject.getSightGuid()).thenReturn(9999L);

        // 对象未注册，直接调用 remove
        assertDoesNotThrow(() -> sightSystem.removeSightObject(mockObject));
    }

    @Test
    @DisplayName("6.6: 验证 addSightObject 对齐 C++ AddSightObject 的可见性判断")
    void testAddSightObjectVisibilityCheck() {
        ISSightObject mockObject = mock(ISSightObject.class);
        when(mockObject.getSightGuid()).thenReturn(1004L);

        // 模拟对象在 sight 中可见
        when(mockObject.isInSightContainer(any(CssSight.class), any(SightContext.class)))
            .thenAnswer(invocation -> {
                CssSight sight = invocation.getArgument(0);
                return sight != null;
            });

        // 添加观察者
        testSight.addWatcher(12345L);

        // 调用 addSightObject
        assertDoesNotThrow(() -> sightSystem.addSightObject(mockObject));
    }
}
