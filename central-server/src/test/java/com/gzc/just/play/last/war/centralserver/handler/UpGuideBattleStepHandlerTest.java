package com.gzc.just.play.last.war.centralserver.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.config.CentralServerDeserializerConfig;
import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 8231 消费侧回归（Scenario S17 / S18）。
 *
 * <p>捕获 handler 投递的具名命令并显式执行，模拟全局 actor 串行消费；
 * 用 mock {@code JdbcTemplate} 验证标脏写回次数与 SQL 参数绑定。</p>
 */
@DisplayName("UpGuideBattleStepHandler：8231 触发落库（S17/S18）")
class UpGuideBattleStepHandlerTest {

    private static final long USER_ID = 10001L;

    @Test
    @DisplayName("S17 8231 SHALL 触发一次具名写回")
    void s17_8231ShallTriggerOneNamedFlush() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_COUNT_GUIDE_ROW), eq(Long.class), anyLong()))
            .thenReturn(1L);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), anyLong()))
            .thenReturn(",1001");
        GuideStepDao dao = new GuideStepDao();
        dao.configure(jdbc);
        dao.loadSteps(USER_ID);
        assertTrue(dao.appendTask(USER_ID, 1002, false), "8242 SHALL 先标脏");

        List<Runnable> commands = new ArrayList<>();
        UpGuideBattleStepHandler handler = new UpGuideBattleStepHandler();
        handler.configure(dao, (route, command) -> commands.add(command));

        handler.handle(message(USER_ID), null);
        assertEquals(1, commands.size(), "handler SHALL 投递一个具名命令");
        commands.get(0).run();
        verify(jdbc, times(1)).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS),
            eq(",1001,1002"), eq(USER_ID));

        handler.handle(message(USER_ID), null);
        commands.get(1).run();
        verify(jdbc, times(1)).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS),
            any(), any());
    }

    @Test
    @DisplayName("S18 反序列化与路由唯一归属 SHALL 齐备")
    void s18_deserializerAndUniqueOwnerShallBeReady() {
        boolean found = false;
        for (MessageDeserializer deserializer
            : CentralServerDeserializerConfig.class.getAnnotationsByType(MessageDeserializer.class)) {
            if (deserializer.messageId() == GuideProgressConsts.MSG_ID_UPDATE_GUIDE_BATTLE_STEP) {
                assertEquals(SSToCS.UpGuideBattleStep.class, deserializer.messageType());
                assertEquals("central-server", deserializer.module());
                found = true;
            }
        }
        assertTrue(found, "8231 SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");

        MessageHandler annotation = UpGuideBattleStepHandler.class.getAnnotation(MessageHandler.class);
        assertNotNull(annotation, "8231 SHALL 有唯一 @MessageHandler 认领者");
        assertEquals(MessagePeer.SS, annotation.peer());
        assertEquals(GuideProgressConsts.MSG_ID_UPDATE_GUIDE_BATTLE_STEP,
            new UpGuideBattleStepHandler().getMessageId());
    }

    private SSToCS.UpGuideBattleStep message(long guid) {
        return SSToCS.UpGuideBattleStep.newBuilder().setGuid(guid).build();
    }
}
