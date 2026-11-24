package com.gzc.just.play.last.war.centralserver.character.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.character.model.Character;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * CharacterRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcCharacterRepository extends AbstractJdbcRepository<Character, Long>
    implements CharacterRepository {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcCharacterRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, Character.class);
    }

    @Override
    public List<Character> findByUserId(Long userId) {
        return query("SELECT * FROM `characters` WHERE `user_id` = ?", userId);
    }

    @Override
    public Optional<Character> findByUserIdAndCharacterName(Long userId, String characterName) {
        return queryOne("SELECT * FROM `characters` WHERE `user_id` = ? AND `character_name` = ?",
            userId, characterName);
    }

    @Override
    public Optional<Character> findByUserIdAndIsMainTrue(Long userId) {
        return queryOne("SELECT * FROM `characters` WHERE `user_id` = ? AND `is_main` = 1", userId);
    }

    @Override
    public List<Character> findByCharacterClass(Integer characterClass) {
        return query("SELECT * FROM `characters` WHERE `character_class` = ?", characterClass);
    }

    @Override
    public Optional<Character> findStrongestCharacter(Long userId) {
        return queryOne("SELECT * FROM `characters` WHERE `user_id` = ? ORDER BY `battle_power` DESC LIMIT 1", userId);
    }

    @Override
    public List<Character> findByLevelBetween(Integer minLevel, Integer maxLevel) {
        return query("SELECT * FROM `characters` WHERE `level` BETWEEN ? AND ?", minLevel, maxLevel);
    }
}
