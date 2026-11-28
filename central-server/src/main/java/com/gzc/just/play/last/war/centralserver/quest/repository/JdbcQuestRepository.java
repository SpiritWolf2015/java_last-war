package com.gzc.just.play.last.war.centralserver.quest.repository;

import java.util.List;

import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * QuestRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcQuestRepository extends AbstractJdbcRepository<Quest, Long>
    implements QuestRepository, ProcessDao {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcQuestRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, Quest.class);
    }

    @Override
    public List<Quest> findByLevelRequiredLessThanEqualOrderByLevelRequired(Integer level) {
        return query("SELECT * FROM `quests` WHERE `level_required` <= ? ORDER BY `level_required`", level);
    }

    @Override
    public List<Quest> findByTypeOrderByLevelRequired(String type) {
        return query("SELECT * FROM `quests` WHERE `type` = ? ORDER BY `level_required`", type);
    }

    @Override
    public List<Quest> findQuestsByLevelRange(Integer minLevel, Integer maxLevel) {
        return query("SELECT * FROM `quests` WHERE `level_required` BETWEEN ? AND ?", minLevel, maxLevel);
    }

    @Override
    public List<Quest> findQuestsWithPrerequisites() {
        return query("SELECT * FROM `quests` WHERE `prerequisites` IS NOT NULL AND LENGTH(`prerequisites`) > 0");
    }
}
