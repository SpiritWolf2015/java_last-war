package com.gzc.just.play.last.war.centralserver.user.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * 教学进度仓储行为回归（Scenario S1 / S2 / S3）。
 *
 * <p>用 {@link org.mockito.Mock} 的 {@code JdbcTemplate} 拦截持久化调用，既验证 SQL
 * 参数绑定，又避免依赖真实数据库。</p>
 */
@DisplayName("GuideStepDao：进度行、追加去重与标脏写回")
class GuideStepDaoTest {

    @Test
    @DisplayName("S1 新号建行与老号加载")
    void s1_newUserShallInsertRowAndOldUserShallLoadSteps() {
        JdbcTemplate jdbc = newJdbc("", 0L);
        GuideStepDao dao = new GuideStepDao();
        dao.configure(jdbc);

        dao.loadSteps(1L);

        verify(jdbc).update(eq(GuideProgressConsts.SQL_INSERT_GUIDE_ROW), eq(1L));
        assertEquals(List.of(), dao.completedTaskIds(1L), "无行时 SHALL 按空进度串处理");
        assertTrue(dao.completedTaskIds(1L).isEmpty(), "新号进度串 SHALL 为空");
        assertFalse(dao.isGuideEnd(1L), "新号 SHALL 未结束");

        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), eq(2L)))
            .thenReturn(",1001");
        dao.loadSteps(2L);
        assertEquals(List.of(1001), dao.completedTaskIds(2L), "老号 SHALL 加载到已保存的进度串");
    }

    @Test
    @DisplayName("S2 追加去重与结束标记")
    void s2_appendShallRejectDuplicatesAndHonourEndMark() {
        JdbcTemplate jdbc = newJdbc("", 1L);
        GuideStepDao dao = new GuideStepDao();
        dao.configure(jdbc);
        dao.loadSteps(7L);

        assertTrue(dao.appendTask(7L, 1001, false));
        assertTrue(dao.appendTask(7L, 1002, false));
        assertFalse(dao.appendTask(7L, 1001, false), "重复 taskId SHALL 被拒绝");
        assertTrue(dao.appendTask(7L, 1003, true));
        assertFalse(dao.appendTask(7L, 1004, false), "含 ok 后 SHALL 拒绝任何追加");

        assertEquals(List.of(1001, 1002, 1003), dao.completedTaskIds(7L));
        assertTrue(dao.isGuideEnd(7L));

        dao.flushChanged(7L);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), captor.capture(), eq(7L));
        assertEquals(",1001,1002,1003,ok", captor.getValue(), "进度串 SHALL 对齐 C++ 拼接格式");
    }

    @Test
    @DisplayName("S3 仅标脏进度串 SHALL 落库")
    void s3_onlyChangedStepsShallBeFlushed() {
        JdbcTemplate jdbc = newJdbc(",1001,1002", 1L);
        GuideStepDao dao = new GuideStepDao();
        dao.configure(jdbc);
        dao.loadSteps(9L);
        dao.completedTaskIds(9L);
        dao.isGuideEnd(9L);

        verify(jdbc, never()).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS), anyString(), anyLong());

        assertTrue(dao.appendTask(9L, 1003, false));
        dao.flushChanged(9L);
        dao.flushChanged(9L);

        verify(jdbc, times(1)).update(eq(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS),
            anyString(), eq(9L));
    }

    private JdbcTemplate newJdbc(String savedSteps, long rowCount) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_COUNT_GUIDE_ROW), eq(Long.class), anyLong()))
            .thenReturn(rowCount);
        when(jdbc.queryForObject(eq(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS), eq(String.class), anyLong()))
            .thenReturn(savedSteps);
        return jdbc;
    }
}
