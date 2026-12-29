package com.gzc.just.play.last.war.centralserver.guild.repository;

import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.guild.model.GuildMember;
import com.gzc.just.play.last.war.centralserver.guild.model.Role;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * GuildMemberRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcGuildMemberRepository extends AbstractJdbcRepository<GuildMember, Long>
    implements GuildMemberRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcGuildMemberRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), GuildMember.class);
    }

    @Override
    public Optional<GuildMember> findByPlayerId(Long playerId) {
        return queryOne("SELECT * FROM `guild_member` WHERE `player_id` = ?", playerId);
    }

    @Override
    public List<GuildMember> findByGuildId(Long guildId) {
        return query("SELECT * FROM `guild_member` WHERE `guild_id` = ?", guildId);
    }

    @Override
    public List<GuildMember> findByGuildIdAndRole(Long guildId, Role role) {
        return query("SELECT * FROM `guild_member` WHERE `guild_id` = ? AND `role` = ?", guildId, role.name());
    }

    @Override
    public int countByGuildId(Long guildId) {
        Integer value = queryScalar("SELECT COUNT(*) FROM `guild_member` WHERE `guild_id` = ?", Integer.class, guildId);
                return value == null ? 0 : value;
    }

    @Override
    public List<GuildMember> findByGuildIdOrderByRole(Long guildId) {
        return query("SELECT * FROM `guild_member` WHERE `guild_id` = ? ORDER BY `role`", guildId);
    }
}
