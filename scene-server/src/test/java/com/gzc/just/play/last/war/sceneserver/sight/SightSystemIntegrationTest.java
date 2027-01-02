package com.gzc.just.play.last.war.sceneserver.sight;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

/**
 * 集成测试：测试 SightSystem 延迟发送、按类型发送、自身+OB 发送、OB-only 发送功能。
 *
 * <p>对应 C++ 函数：
 * <ul>
 *   <li>{@code CSSBattle::SendMsgToWatchers}（延迟发送分支）</li>
 *   <li>{@code CSSGameUnit::SendMsgToWatchersByType}</li>
 *   <li>{@code CSSBattle::SendMsgToSelfAndOB}</li>
 *   <li>{@code CSSBattle::SendMsgToOB}</li>
 * </ul>
 */
class SightSystemIntegrationTest {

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
    // 10.1 测试延迟发送场景：对象消失后延迟 3000ms 发送消失消息
    // --------------------------------------------------------------------------

    @Test
    void testDelayDisappearMessage() throws Exception {
        // 模拟对象消失消息
        int msgId = 1001; // 假设是消失消息的 ID
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{1, 2, 3};
        when(mockMsg.toByteArray()).thenReturn(payload);

        Set<Long> watcherGuids = new HashSet<>();
        watcherGuids.add(1001L);
        watcherGuids.add(1002L);

        // 延迟 3000ms 发送
        long delayTimeMs = 3000L;
        sightSystem.sendMsgToWatchers(mockMsg, msgId, watcherGuids, delayTimeMs);

        // 验证消息被加入延迟队列，而不是立即发送
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());

        // 在延迟时间之前调用 processDelayedMessages，验证消息还未到期
        sightSystem.processDelayedMessages(System.currentTimeMillis());
        verify(mockUnicastOutbound, never()).sendToUser(anyLong(), anyInt(), any());

        // 等待延迟时间过后
        Thread.sleep(delayTimeMs + 100L);

        // 调用 processDelayedMessages，验证消息被发送
        sightSystem.processDelayedMessages(System.currentTimeMillis());
        verify(mockUnicastOutbound, times(1)).sendToUser(1001L, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(1002L, msgId, payload);
    }

    // --------------------------------------------------------------------------
    // 10.2 测试按类型发送场景：仅向 OB 观众发送消息
    // --------------------------------------------------------------------------

    @Test
    void testSendMsgToOB_onlySendsToOBWatchers() {
        // 模拟 OB 观众列表
        Set<Long> obWatchers = new HashSet<>();
        obWatchers.add(2001L);
        obWatchers.add(2002L);
        doReturn(obWatchers).when(sightSystem).getObWatchers();

        // 调用 sendMsgToOB
        int msgId = 2001;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{4, 5, 6};
        when(mockMsg.toByteArray()).thenReturn(payload);

        sightSystem.sendMsgToOB(mockMsg, msgId);

        // 验证消息仅发送给 OB 观众
        verify(mockUnicastOutbound, times(1)).sendToUser(2001L, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(2002L, msgId, payload);
    }

    // --------------------------------------------------------------------------
    // 10.3 测试自身+OB 发送场景：向自身玩家和 OB 观众发送消息
    // --------------------------------------------------------------------------

    @Test
    void testSendMsgToSelfAndOB_sendsToSelfAndOBWatchers() {
        // 模拟 OB 观众列表
        Set<Long> obWatchers = new HashSet<>();
        obWatchers.add(2001L);
        obWatchers.add(2002L);
        doReturn(obWatchers).when(sightSystem).getObWatchers();

        // 调用 sendMsgToSelfAndOB
        int msgId = 3001;
        com.google.protobuf.Message mockMsg = mock(com.google.protobuf.Message.class);
        byte[] payload = new byte[]{7, 8, 9};
        when(mockMsg.toByteArray()).thenReturn(payload);

        long selfUserGuid = 1001L;
        sightSystem.sendMsgToSelfAndOB(mockMsg, msgId, selfUserGuid);

        // 验证消息发送给自身玩家和 OB 观众
        verify(mockUnicastOutbound, times(1)).sendToUser(selfUserGuid, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(2001L, msgId, payload);
        verify(mockUnicastOutbound, times(1)).sendToUser(2002L, msgId, payload);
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
