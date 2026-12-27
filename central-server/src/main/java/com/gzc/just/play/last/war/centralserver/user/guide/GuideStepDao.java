package com.gzc.just.play.last.war.centralserver.user.guide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 新手教学进度仓储（移植 C++ {@code SUserGuideSteps} 及其落库链，
 * {@code CentralServer/CSBattleMgr/CSUserDBDataStruct.h:333-399}、
 * {@code CSUserDbDataMgr.cpp:172}、{@code CSUserMgr.cpp:660-703}）。
 *
 * <p>进程级作用域、全局 actor owner 线程：运行态用普通 {@link Map}，
 * SHALL NOT 加锁 / 原子类 / 并发容器；进度串的解析、去重、标脏与写回全由本类具名入口收口，
 * service SHALL NOT 直接写实体（J7）。SQL 参数一律占位符绑定。</p>
 */
@Singleton
public class GuideStepDao implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideStepDao() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideStepDao.class);

    private final Map<Long, GuideStepState> states = new HashMap<>();

    private JdbcTemplate jdbcTemplate;

    /**
     * 由启动壳显式注入持久化模板。
     *
     * @param jdbcTemplate 原生 JDBC 模板
     */
    public void configure(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 加载进度：对齐 C++ 三表联查取 {@code obj_cs_guide_com_steps}；无行时按新号惰性补行。 */
    public void loadSteps(long userId) {
        insertRowIfAbsent(userId);
        String steps = jdbcTemplate.queryForObject(GuideProgressConsts.SQL_SELECT_GUIDE_STEPS, String.class, userId);
        GuideStepState state = new GuideStepState();
        state.setCsContinueGuide(steps == null ? "" : steps);
        states.put(userId, state);
    }

    /**
     * 追加已完成任务 id（对齐 C++ {@code UpdateGuideInfo(taskId, b)}）。
     *
     * @param userId 玩家 id
     * @param taskId 任务 id
     * @param markEnd 是否同时追加结束标记
     * @return true 表示追加并标脏，false 表示已存在或教学已结束而拒绝
     */
    public boolean appendTask(long userId, int taskId, boolean markEnd) {
        GuideStepState state = states.get(userId);
        if (state == null || containsTask(state, taskId)) {
            return false;
        }
        StringBuilder builder = new StringBuilder(state.getCsContinueGuide());
        builder.append(GuideProgressConsts.GUIDE_SIGN).append(taskId);
        if (markEnd) {
            builder.append(GuideProgressConsts.GUIDE_SIGN).append(GuideProgressConsts.GUIDE_END_MARK);
        }
        state.setCsContinueGuide(builder.toString());
        state.setChanged(true);
        return true;
    }

    /**
     * 返回进度串拆出的已完成任务 id 列表（空段与非数字段跳过）。
     *
     * @param userId 玩家 id
     * @return 已完成任务 id 列表
     */
    public List<Integer> completedTaskIds(long userId) {
        List<Integer> result = new ArrayList<>();
        GuideStepState state = states.get(userId);
        if (state == null) {
            return result;
        }
        String[] parts = state.getCsContinueGuide().split(GuideProgressConsts.GUIDE_SIGN);
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                result.add(Integer.valueOf(part));
            } catch (NumberFormatException e) {
                LOGGER.debug("Skip non-numeric guide step segment: {}", part);
            }
        }
        return result;
    }

    /**
     * 教学是否整体结束（对齐 C++ {@code ifGuideEnd}）。
     *
     * @param userId 玩家 id
     * @return 是否含结束标记
     */
    public boolean isGuideEnd(long userId) {
        GuideStepState state = states.get(userId);
        return state != null && state.getCsContinueGuide().contains(GuideProgressConsts.GUIDE_END_MARK);
    }

    /** 仅标脏进度串 SHALL 落库（对齐 C++ {@code GetCurtGuideInfo} 的 bIsChange 门控）。 */
    public void flushChanged(long userId) {
        GuideStepState state = states.get(userId);
        if (state == null || !state.isChanged()) {
            return;
        }
        jdbcTemplate.update(GuideProgressConsts.SQL_UPDATE_GUIDE_STEPS, state.getCsContinueGuide(), userId);
        state.setChanged(false);
    }

    private boolean containsTask(GuideStepState state, int taskId) {
        if (state.getCsContinueGuide().contains(GuideProgressConsts.GUIDE_END_MARK)) {
            return true;
        }
        return state.getCsContinueGuide().contains(String.valueOf(taskId));
    }

    private void insertRowIfAbsent(long userId) {
        Long count = jdbcTemplate.queryForObject(GuideProgressConsts.SQL_COUNT_GUIDE_ROW, Long.class, userId);
        if (count == null || count == 0L) {
            jdbcTemplate.update(GuideProgressConsts.SQL_INSERT_GUIDE_ROW, userId);
        }
    }
}
