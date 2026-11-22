package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * game_configs 表的原生 JDBC 仓储（ProcessDao）。
 *
 * <p>完全使用 java.sql.* 手写 Connection / PreparedStatement / ResultSet 映射，
 * 不依赖 Spring JdbcTemplate 与 JPA；数据源由构造器注入，供第 5 / 6 批装配切换使用。
 */
public class GameConfigJdbcRepository implements ProcessDao {

    /** 按配置键查询。 */
    private static final String SELECT_BY_KEY =
        "SELECT config_id, config_key, config_value, config_type, config_group "
            + "FROM game_configs WHERE config_key = ?";

    /** 插入一行并回填自增主键。 */
    private static final String INSERT_SQL =
        "INSERT INTO game_configs (config_key, config_value, config_type, config_group) VALUES (?, ?, ?, ?)";

    /** 按配置键删除。 */
    private static final String DELETE_BY_KEY = "DELETE FROM game_configs WHERE config_key = ?";

    private final DataSource dataSource;

    /**
     * 构造仓储。
     *
     * @param dataSource 原生 JDBC 数据源
     */
    public GameConfigJdbcRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 保存配置行并回填自增主键。
     *
     * @param row 待保存行
     * @return 回填主键后的行
     */
    public GameConfigRow save(GameConfigRow row) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, row.getConfigKey());
            ps.setString(2, row.getConfigValue());
            ps.setString(3, row.getConfigType());
            ps.setString(4, row.getConfigGroup());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    row.setConfigId(keys.getLong(1));
                }
            }
            return row;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save game_configs row", e);
        }
    }

    /**
     * 按配置键查询。
     *
     * @param configKey 配置键
     * @return 命中行，未命中时为空
     */
    public Optional<GameConfigRow> findByKey(String configKey) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(SELECT_BY_KEY)) {
            ps.setString(1, configKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to query game_configs by key", e);
        }
    }

    /**
     * 按配置键删除。
     *
     * @param configKey 配置键
     * @return 是否实际删除了行
     */
    public boolean deleteByKey(String configKey) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(DELETE_BY_KEY)) {
            ps.setString(1, configKey);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete game_configs by key", e);
        }
    }

    /** 把当前 ResultSet 行映射为配置行。 */
    private GameConfigRow mapRow(ResultSet rs) throws SQLException {
        GameConfigRow row = new GameConfigRow();
        row.setConfigId(rs.getLong("config_id"));
        row.setConfigKey(rs.getString("config_key"));
        row.setConfigValue(rs.getString("config_value"));
        row.setConfigType(rs.getString("config_type"));
        row.setConfigGroup(rs.getString("config_group"));
        return row;
    }
}
