package com.gzc.just.play.last.war.sceneserver.sight;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;

/**
 * 测试 SightSystem 延迟发送和按类型发送功能。
 *
 * <p>对应 C++ 函数：
 * <ul>
 *   <li>{@code CSSBattle::SendMsgToWatchers}（延迟发送分支）</li>
 *   <li>{@code CSSGameUnit::SendMsgToWatchersByType}</li>
 *   <li>{@code CSSBattle::SendMsgToSelfAndOB}</li>
 *   <li>{@code CSSBattle::SendMsgToOB}</li>
 * </ul>
 */
class SightSystemDelaySendTest {

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession mockSession;

    @Mock
    private CssSightMgr mockCssSightMgr;

    @Mock
    private BattleUnicastOutbound mockUnicastOutbound;

    private SightSystem sightSystem;

    private static final long TEST_BATTLE_ID = 12345L;

    @BeforeEach
    void setUp() throws Exception {
        MockitoAnnotations.openMocks(this);

        when(mockSession.getCapabilityBundle().getBattleId()).thenReturn(TEST_BATTLE_ID);
        when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockUnicastOutbound);

        // 使用 spy 允许部分真实行为，同时 mock 内部依赖
        sightSystem = spy(new SightSystem(mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getCapabilityBundle(),
            mockSession.getPlayerRegistry(), mockSession.getUnitRegistry(),
            QuerySupport.unitQuery(), new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao()),
            new CssSightMgr(), new ProcessGameObjectCampQueryDao()));
        setField(sightSystem, "cssSightMgr", mockCssSightMgr);
    }

    @AfterEach
    void tearDown() throws Exception {
        MockitoAnnotations.openMocks(this).close();
    }

    // --------------------------------------------------------------------------
    // sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)
    // 对齐 C++ SendMsgToWatchers 延迟发送分支
    // --------------------------------------------------------------------------

    @Test
    void testSendMsgToWatchers_withDelay_queuesMessage() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1, 2, 3};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);
        watcherGuids.add(1002L);

        // 延迟 1000ms 发送
        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids, 1000L);

        // 验证消息被加入延迟队列，而不是立即发送
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());

        // 验证延迟队列不为空
        // 注意：delayedSendMsgQueue 是私有字段，需要通过 tick 来验证
        // 这里我们通过调用 tick 并传入当前时间来验证消息还未到期
        sightSystem.tick(System.currentTimeMillis(),
            new HashMap<>(),
            new HashMap<>());
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());
    }

    @Test
    void testSendMsgToWatchers_withDelay_processesWhenReady() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1, 2, 3};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        // 延迟 100ms 发送
        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids, 100L);

        // 验证消息被加入延迟队列，而不是立即发送
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());

        // 等待延迟时间过后
        try {
            Thread.sleep(150L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // 直接调用 processDelayedMessages，传入当前时间
        // 注意：不使用tick方法，因为它会执行很多其他操作
        sightSystem.processDelayedMessages(System.currentTimeMillis());

        // 验证消息被发送
        verify(mockUnicastOutbound, times(1)).sendToUser(1001L, msgId, payload);
    }

    @Test
    void testSendMsgToWatchers_noDelay_sendsImmediately() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1, 2, 3};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);
        watcherGuids.add(1002L);

        // 不延迟，立即发送
        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids, 0L);

        // 验证消息立即发送
        verify(mockUnicastOutbound, times(1)).sendToUser(1001L, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(1002L, msgId, payload);
    }

    // --------------------------------------------------------------------------
    // sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs)
    // 对齐 C++ SendMsgToWatchersByType
    // --------------------------------------------------------------------------

    @Test
    void testSendMsgToWatchersByType_ALL_callsSendMsgToWatchers() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        // 调用 sendMsgToWatchersByType with ALL
        sightSystem.sendMsgToWatchersByType(SightMsgType.ALL, mockMsg, msgId, watcherGuids, 0L);

        // 验证 sendMsgToWatchers 被调用
        verify(sightSystem, times(1)).sendMsgToWatchers(mockMsg, msgId, watcherGuids, 0L);
    }

    @Test
    void testSendMsgToWatchersByType_SELF_AND_OB_callsSendMsgToWatchers() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        // 调用 sendMsgToWatchersByType with SELF_AND_OB
        sightSystem.sendMsgToWatchersByType(SightMsgType.SELF_AND_OB, mockMsg, msgId, watcherGuids, 0L);

        // 验证 sendMsgToWatchers 被调用
        verify(sightSystem, times(1)).sendMsgToWatchers(mockMsg, msgId, watcherGuids, 0L);
    }

    @Test
    void testSendMsgToWatchersByType_OB_ONLY_doesNothing() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        // 调用 sendMsgToWatchersByType with OB_ONLY
        sightSystem.sendMsgToWatchersByType(SightMsgType.OB_ONLY, mockMsg, msgId, watcherGuids, 0L);

        // 验证 sendMsgToWatchers 未被调用（C++ 中 OB_ONLY 类型的消息不通过此方法发送）
        verify(sightSystem, never()).sendMsgToWatchers(any(), anyInt(), any(), anyLong());
    }

    @Test
    void testSendMsgToWatchersByTypeDefaultCallsSendMsgToWatchers() {
        int msgId = 777;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);

        // 调用 sendMsgToWatchersByType with DEFAULT
        sightSystem.sendMsgToWatchersByType(SightMsgType.DEFAULT, mockMsg, msgId, watcherGuids, 0L);

        // 验证 sendMsgToWatchers 被调用
        verify(sightSystem, times(1)).sendMsgToWatchers(mockMsg, msgId, watcherGuids, 0L);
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
