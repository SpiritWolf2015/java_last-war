package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;

@DisplayName("BattleActorRuntime：actor 壳层与 inbox 边界")
class BattleActorRuntimeTest {

    private static BattleMessageRouter routerFor(BattleMessageHandler handler, int... msgIds) {
        BattleSeed seed = new BattleSeed(1L, "test", 112L, SceneBattleType.MATCH, null, null);
        Map<Integer, BattleMessageHandler> gcNormal = new HashMap<>();
        for (int msgId : msgIds) {
            gcNormal.put(msgId, handler);
        }
        return new BattleMessageRouter(seed, gcNormal, new HashMap<>(), new HashMap<>(), new HashMap<>());
    }

    @Test
    @DisplayName("单帧 drain 应保持 command -> message -> tick 顺序")
    void drainOneFrameShouldProcessCommandBeforeMessageAndTick() {
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        when(session.getCapabilityBundle().getBattleId()).thenReturn(9101L);
        when(session.getBattleName()).thenReturn("actor-order");

        BattleThreadContext context = new BattleThreadContext(session.getCapabilityBundle().getBattleId(),
            session.getBattleName());
        context.bindCommandExecutor(cmd -> cmd.execute(session));
        BattleActorRuntime runtime = new BattleActorRuntime(context, mock(BattleTickDispatcher.class));
        List<String> events = new ArrayList<>();

        assertTrue(runtime.offerMessage(new NetMessage(101L, 2001, new byte[0], null)));
        assertTrue(runtime.offerCommand(s -> events.add("command")));

        runtime.drainOneFrame(message -> events.add("message-" + message.getMessageId()),
            nowMillis -> events.add("tick"));

        assertEquals(List.of("command", "message-2001", "tick"), events);
        assertEquals(0, runtime.getQueueSize());
    }

    @Test
    @DisplayName("单帧 drain 应遵守 command/message 上限，剩余输入留到下一帧")
    void drainOneFrameShouldRespectPerFrameLimits() {
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        when(session.getCapabilityBundle().getBattleId()).thenReturn(9102L);
        when(session.getBattleName()).thenReturn("actor-limit");

        BattleThreadContext context = new BattleThreadContext(session.getCapabilityBundle().getBattleId(),
            session.getBattleName());
        context.bindCommandExecutor(cmd -> cmd.execute(session));
        BattleActorRuntime runtime = new BattleActorRuntime(context, mock(BattleTickDispatcher.class));
        AtomicInteger commandCount = new AtomicInteger();
        AtomicInteger messageCount = new AtomicInteger();
        AtomicInteger tickCount = new AtomicInteger();

        for (int i = 0; i < BattleActorRuntime.MAX_COMMANDS_PER_TICK + 5; i++) {
            assertTrue(runtime.offerCommand(s -> commandCount.incrementAndGet()));
        }
        for (int i = 0; i < BattleActorRuntime.MAX_MESSAGES_PER_TICK + 7; i++) {
            assertTrue(runtime.offerMessage(new NetMessage(201L, 3000 + i, new byte[0], null)));
        }

        runtime.drainOneFrame(message -> messageCount.incrementAndGet(), nowMillis -> tickCount.incrementAndGet());

        assertEquals(BattleActorRuntime.MAX_COMMANDS_PER_TICK, commandCount.get());
        assertEquals(BattleActorRuntime.MAX_MESSAGES_PER_TICK, messageCount.get());
        assertEquals(1, tickCount.get());
        assertEquals(12, runtime.getQueueSize());
    }

    @Test
    @DisplayName("BattleSession facade 应通过 BattleActorRuntime 驱动消息处理与 stop")
    void battleSessionFacadeShouldDelegateToActorRuntime() throws Exception {
        BattleSession session = BattleSessions.create(9103L, "actor-facade");
        CountDownLatch messageHandled = new CountDownLatch(1);
        AtomicInteger processedMessages = new AtomicInteger();

        session.setBattleMessageRouter(routerFor((playerId, messageId, messageBytes, ctx) -> {
            processedMessages.incrementAndGet();
            messageHandled.countDown();
        }, 4001));

        session.start();
        try {
            assertTrue(session.isRunning());
            assertNotNull(session.getProcessingThread());
            assertTrue(session.getCapabilityBundle().submitMessage(301L, 4001, new byte[0], null));
            assertTrue(messageHandled.await(2, TimeUnit.SECONDS), "消息应由 BattleActorRuntime 驱动处理");
            assertEquals(1, processedMessages.get());
        } finally {
            session.stop();
        }

        assertFalse(session.isRunning());
        assertFalse(session.submitCommand(s -> {
        }));
    }

    @Test
    @DisplayName("battle 线程内 submitCommand 应直接执行而非下一帧再入队")
    void submitCommandInsideBattleThreadShouldExecuteImmediately() throws Exception {
        BattleSession session = BattleSessions.create(9104L, "actor-inline-command");
        CountDownLatch handled = new CountDownLatch(1);
        List<Integer> events = new CopyOnWriteArrayList<>();
        AtomicInteger queueSizeAfterInlineCommand = new AtomicInteger(-1);

        session.setBattleMessageRouter(routerFor((playerId, messageId, messageBytes, ctx) -> {
            events.add(messageId);
            if (messageId == 5001) {
                assertTrue(session.submitCommand(s -> events.add(9001)));
                queueSizeAfterInlineCommand.set(session.getQueueSize());
                handled.countDown();
            }
        }, 5001, 5002));

        session.start();
        try {
            assertTrue(session.getCapabilityBundle().submitMessage(301L, 5001, new byte[0], null));
            assertTrue(handled.await(2, TimeUnit.SECONDS));
            assertEquals(List.of(5001, 9001), events);
            assertEquals(0, queueSizeAfterInlineCommand.get(), "battle 线程内 command 不应再残留到队列");
        } finally {
            session.stop();
        }
    }

    @Test
    @DisplayName("battle 线程内 submitMessage 应直接处理而非等下一帧 drain")
    void submitMessageInsideBattleThreadShouldProcessImmediately() throws Exception {
        BattleSession session = BattleSessions.create(9105L, "actor-inline-message");
        CountDownLatch handled = new CountDownLatch(1);
        List<Integer> events = new CopyOnWriteArrayList<>();
        AtomicInteger queueSizeAfterInlineMessage = new AtomicInteger(-1);

        session.setBattleMessageRouter(routerFor((playerId, messageId, messageBytes, ctx) -> {
            events.add(messageId);
            if (messageId == 5001) {
                assertTrue(session.getCapabilityBundle().submitMessage(playerId, 5002, new byte[0], null));
                queueSizeAfterInlineMessage.set(session.getQueueSize());
                handled.countDown();
            }
        }, 5001, 5002));

        session.start();
        try {
            assertTrue(session.getCapabilityBundle().submitMessage(301L, 5001, new byte[0], null));
            assertTrue(handled.await(2, TimeUnit.SECONDS));
            assertEquals(List.of(5001, 5002), events);
            assertEquals(0, queueSizeAfterInlineMessage.get(), "battle 线程内 message 不应再残留到队列");
        } finally {
            session.stop();
        }
    }
}
