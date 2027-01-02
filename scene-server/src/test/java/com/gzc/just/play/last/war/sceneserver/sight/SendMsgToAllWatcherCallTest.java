package com.gzc.just.play.last.war.sceneserver.sight;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;

/**
 * 测试 SightSystem.sendMsgToAllWatcher 两个重载 & sendMsgToWatchers 的正确性。
 *
 * <p>对应 C++ 函数：
 * <ul>
 *   <li>{@code CSSBattle::SendMsgToAllWatcher(sMsg, n32MsgID, CSSGameUnit* pGU)}（重载1）</li>
 *   <li>{@code CSSBattle::SendMsgToAllWatcher(sMsg, n32MsgID)}（重载2）</li>
 *   <li>{@code CSSBattle::SendMsgToWatchers(sMsg, n32MsgID, cTempUserMap)}</li>
 * </ul>
 */
class SendMsgToAllWatcherCallTest {

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession mockSession;

    @Mock
    private CssSightMgr mockCssSightMgr;

    @Mock
    private BattleOutbound mockBattleOutbound;

    @Mock
    private BattleUnicastOutbound mockUnicastOutbound;

    private SightSystem sightSystem;

    private static final long TEST_BATTLE_ID = 12345L;

    @BeforeEach
    void setUp() throws Exception {
        MockitoAnnotations.openMocks(this);

        when(mockSession.getCapabilityBundle().getBattleId()).thenReturn(TEST_BATTLE_ID);
        when(mockSession.getCapabilityBundle().getBattleOutboundInternal()).thenReturn(mockBattleOutbound);
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockUnicastOutbound);

        // 使用 spy 允许部分真实行为，同时 mock 内部依赖
        // SightSystem 只有一个带 BattleSession 参数的构造函数
        sightSystem = spy(new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao()));
        // 通过反射注入其他 mock 字段（session 已通过构造函数设置）
        setField(sightSystem, "cssSightMgr", mockCssSightMgr);
    }

    @AfterEach
    void tearDown() throws Exception {
        MockitoAnnotations.openMocks(this).close();
    }

    // --------------------------------------------------------------------------
    // 重载1：sendMsgToAllWatcher(objGuid, msg, msgId)
    // 对齐 C++ SendMsgToAllWatcher(sMsg, n32MsgID, CSSGameUnit* pGU)
    // --------------------------------------------------------------------------

    @Test
    void testOverload1_delegatesToAoiSendToVisibleWatchers() {
        // 验证重载1 委托给 aoiSendToVisibleWatchers
        long objGuid = 1001L;
        int msgId = 999;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        // 直接调用重载1
        sightSystem.sendMsgToAllWatcher(objGuid, mockMsg, msgId);

        // 验证 aoiSendToVisibleWatchers 被调用（通过 spy）
        verify(sightSystem, times(1)).aoiSendToVisibleWatchers(objGuid, msgId, mockMsg);
    }

    @Test
    void testOverload1_objGuidInvalid_doesNotThrow() {
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(0L, mockMsg, 999));
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(-1L, mockMsg, 999));
    }

    @Test
    void testOverload1_msgNull_doesNotThrow() {
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(1001L, null, 999));
    }

    // --------------------------------------------------------------------------
    // 重载2：sendMsgToAllWatcher(msg, msgId)
    // 对齐 C++ SendMsgToAllWatcher(sMsg, n32MsgID)
    // --------------------------------------------------------------------------

    @Test
    void testOverload2_broadcastsToAllWatchers() {
        int msgId = 888;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        sightSystem.sendMsgToAllWatcher(mockMsg, msgId);

        verify(mockBattleOutbound, times(1))
            .broadcast(TEST_BATTLE_ID, mockMsg, msgId);
    }

    @Test
    void testOverload2_msgNull_doesNotThrow() {
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(null, 888));
    }

    @Test
    void testOverload2_msgIdInvalid_doesNotThrow() {
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(mockMsg, 0));
        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(mockMsg, -1));
    }

    @Test
    void testOverload2_outboundNull_doesNotThrow() {
        when(mockSession.getCapabilityBundle().getBattleOutboundInternal()).thenReturn(null);
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        assertDoesNotThrow(() -> sightSystem.sendMsgToAllWatcher(mockMsg, 888));
        verify(mockBattleOutbound, never()).broadcast(anyLong(), any(), anyInt());
    }

    // --------------------------------------------------------------------------
    // sendMsgToWatchers(msg, msgId, watcherGuids)
    // 对齐 C++ SendMsgToWatchers
    // --------------------------------------------------------------------------

    @Test
    void testSendMsgToWatchers_sendsToEachWatcher() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1, 2, 3};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);
        watcherGuids.add(1002L);

        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids);

        verify(mockUnicastOutbound, times(1)).sendToUser(1001L, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(1002L, msgId, payload);
    }

    @Test
    void testSendMsgToWatchers_filtersInvalidGuids() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);
        watcherGuids.add(0L);
        watcherGuids.add(-1L);
        watcherGuids.add(null);

        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids);

        verify(mockUnicastOutbound, times(1)).sendToUser(1001L, msgId, payload);
        verify(mockUnicastOutbound, times(0)).sendToUser(eq(0L), anyInt(), any());
        verify(mockUnicastOutbound, times(0)).sendToUser(eq(-1L), anyInt(), any());
    }

    @Test
    void testSendMsgToWatchers_emptySet_doesNotThrow() {
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        assertDoesNotThrow(() -> sightSystem.sendMsgToWatchers(mockMsg, 777, Collections.emptySet()));
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());
    }

    @Test
    void testSendMsgToWatchers_nullSet_doesNotThrow() {
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        assertDoesNotThrow(() -> sightSystem.sendMsgToWatchers(mockMsg, 777, null));
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());
    }

    @Test
    void testSendMsgToWatchers_unicastOutboundNull_doesNotThrow() {
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(null);
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        assertDoesNotThrow(() ->
                sightSystem.sendMsgToWatchers(mockMsg, 777, watcherGuids));
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());
    }

    // --------------------------------------------------------------------------
    // 工具方法
    // --------------------------------------------------------------------------

    private static void setField(Object target, String fieldName, Object value) {
        try {
            java.lang.reflect.Field field = findField(target.getClass(), fieldName);
            if (field != null) {
                field.setAccessible(true);
                field.set(target, value);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    private static java.lang.reflect.Field findField(Class<?> clazz, String fieldName) {
        Class<?> current = clazz;
        while (current != null) {
            for (java.lang.reflect.Field f : current.getDeclaredFields()) {
                if (f.getName().equals(fieldName)) {
                    return f;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }
}
