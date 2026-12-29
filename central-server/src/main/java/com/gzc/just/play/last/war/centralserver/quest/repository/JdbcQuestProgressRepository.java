package com.gzc.just.play.last.war.centralserver.quest.repository;

import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.quest.model.QuestProgress;
import com.gzc.just.play.last.war.centralserver.quest.model.Status;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * QuestProgressRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcQuestProgressRepository extends AbstractJdbcRepository<QuestProgress, Long>
    implements QuestProgressRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcQuestProgressRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), QuestProgress.class);
    }

    @Override
    public List<QuestProgress> findByPlayerId(Long playerId) {
        return query("SELECT * FROM `quest_progress` WHERE `player_id` = ?", playerId);
    }

    @Override
    public Optional<QuestProgress> findByPlayerIdAndQuestId(Long playerId, Long questId) {
        return queryOne("SELECT * FROM `quest_progress` WHERE `player_id` = ? AND `quest_id` = ?", playerId, questId);
    }

    @Override
    public List<QuestProgress> findByPlayerIdAndStatus(Long playerId, Status status) {
        return query("SELECT * FROM `quest_progress` WHERE `player_id` = ? AND `status` = ?", playerId, status.name());
    }

    @Override
    public List<QuestProgress> findByQuestId(Long questId) {
        return query("SELECT * FROM `quest_progress` WHERE `quest_id` = ?", questId);
    }

    @Override
    public void updateProgress(Long playerId, Long questId, Integer progress) {
        update("UPDATE `quest_progress` SET `progress` = ? WHERE `player_id` = ? AND `quest_id` = ?",
            progress, playerId, questId);
    }

    @Override
    public void updateStatus(Long playerId, Long questId, Status status) {
        update("UPDATE `quest_progress` SET `status` = ? WHERE `player_id` = ? AND `quest_id` = ?",
            status.name(), playerId, questId);
    }

    @Override
    public void deleteByPlayerId(Long playerId) {
        update("DELETE FROM `quest_progress` WHERE `player_id` = ?", playerId);
    }

    @Override
    public Long countCompletedQuestsByPlayerId(Long playerId) {
        return queryScalar(
            "SELECT COUNT(*) FROM `quest_progress` WHERE `player_id` = ? AND `status` = ?",
            Long.class, playerId, "COMPLETED");
    }
}
