package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * npc_configs 表的原生 JDBC 仓储（ProcessDao）。
 *
 * <p>完全使用 java.sql.* 手写 Connection / PreparedStatement / ResultSet 映射，
 * 不依赖 Spring JdbcTemplate 与 JPA；数据源由构造器注入。
 */
public class NpcConfigJdbcRepository implements ProcessDao {

    /** 查询列清单。 */
    private static final String COLUMNS =
        "npc_id, npc_name, npc_type, level, health, attack, defense, behavior_type, ai_config";

    /** 按主键查询。 */
    private static final String SELECT_BY_ID =
        "SELECT " + COLUMNS + " FROM npc_configs WHERE npc_id = ?";

    /** 按 NPC 类型查询多行。 */
    private static final String SELECT_BY_TYPE =
        "SELECT " + COLUMNS + " FROM npc_configs WHERE npc_type = ?";

    /** 插入一行并回填自增主键。 */
    private static final String INSERT_SQL =
        "INSERT INTO npc_configs (npc_name, npc_type, level, health, attack, defense, behavior_type, ai_config) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private final DataSource dataSource;

    /**
     * 构造仓储。
     *
     * @param dataSource 原生 JDBC 数据源
     */
    public NpcConfigJdbcRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 保存 NPC 配置行并回填自增主键。
     *
     * @param row 待保存行
     * @return 回填主键后的行
     */
    public NpcConfigRow save(NpcConfigRow row) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, row.getNpcName());
            ps.setInt(2, row.getNpcType());
            ps.setInt(3, row.getLevel());
            ps.setInt(4, row.getHealth());
            ps.setInt(5, row.getAttack());
            ps.setInt(6, row.getDefense());
            ps.setInt(7, row.getBehaviorType());
            ps.setString(8, row.getAiConfig());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    row.setNpcId(keys.getLong(1));
                }
            }
            return row;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save npc_configs row", e);
        }
    }

    /**
     * 按主键查询。
     *
     * @param npcId NPC 主键
     * @return 命中行，未命中时为空
     */
    public Optional<NpcConfigRow> findById(long npcId) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(SELECT_BY_ID)) {
            ps.setLong(1, npcId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to query npc_configs by id", e);
        }
    }

    /**
     * 按 NPC 类型查询全部匹配行。
     *
     * @param npcType NPC 类型
     * @return 匹配行列表，无匹配时为空列表
     */
    public List<NpcConfigRow> findByType(int npcType) {
        List<NpcConfigRow> rows = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(SELECT_BY_TYPE)) {
            ps.setInt(1, npcType);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapRow(rs));
                }
            }
            return rows;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to query npc_configs by type", e);
        }
    }

    /** 把当前 ResultSet 行映射为 NPC 配置行（列序敏感）。 */
    private NpcConfigRow mapRow(ResultSet rs) throws SQLException {
        NpcConfigRow row = new NpcConfigRow();
        row.setNpcId(rs.getLong("npc_id"));
        row.setNpcName(rs.getString("npc_name"));
        row.setNpcType(rs.getInt("npc_type"));
        row.setLevel(rs.getInt("level"));
        row.setHealth(rs.getInt("health"));
        row.setAttack(rs.getInt("attack"));
        row.setDefense(rs.getInt("defense"));
        row.setBehaviorType(rs.getInt("behavior_type"));
        row.setAiConfig(rs.getString("ai_config"));
        return row;
    }
}
