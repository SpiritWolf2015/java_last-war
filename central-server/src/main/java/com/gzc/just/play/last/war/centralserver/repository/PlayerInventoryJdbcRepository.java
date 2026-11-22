package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * player_inventory 表的原生 JDBC 仓储（ProcessDao）。
 *
 * <p>完全使用 java.sql.* 手写 Connection / PreparedStatement / ResultSet 映射，
 * 不依赖 Spring JdbcTemplate 与 JPA；数据源由构造器注入。
 */
public class PlayerInventoryJdbcRepository implements ProcessDao {

    /** 查询列清单。 */
    private static final String COLUMNS =
        "inventory_id, player_id, item_id, item_name, item_type, quantity, is_equipped, created_at";

    /** 按玩家查询全部行（WHERE 条件为语义关键）。 */
    private static final String SELECT_BY_PLAYER =
        "SELECT " + COLUMNS + " FROM player_inventory WHERE player_id = ?";

    /** 按玩家统计行数。 */
    private static final String COUNT_BY_PLAYER =
        "SELECT COUNT(*) FROM player_inventory WHERE player_id = ?";

    /** 插入一行并回填自增主键。 */
    private static final String INSERT_SQL =
        "INSERT INTO player_inventory (player_id, item_id, item_name, item_type, quantity, is_equipped, created_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private final DataSource dataSource;

    /**
     * 构造仓储。
     *
     * @param dataSource 原生 JDBC 数据源
     */
    public PlayerInventoryJdbcRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 保存背包行并回填自增主键。
     *
     * @param row 待保存行
     * @return 回填主键后的行
     */
    public PlayerInventoryRow save(PlayerInventoryRow row) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, row.getPlayerId());
            ps.setLong(2, row.getItemId());
            ps.setString(3, row.getItemName());
            ps.setInt(4, row.getItemType());
            ps.setInt(5, row.getQuantity());
            ps.setInt(6, row.getIsEquipped());
            ps.setString(7, row.getCreatedAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    row.setInventoryId(keys.getLong(1));
                }
            }
            return row;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save player_inventory row", e);
        }
    }

    /**
     * 按玩家查询全部背包行。
     *
     * @param playerId 玩家 ID
     * @return 该玩家的行列表，无匹配时为空列表
     */
    public List<PlayerInventoryRow> findByPlayerId(long playerId) {
        List<PlayerInventoryRow> rows = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(SELECT_BY_PLAYER)) {
            ps.setLong(1, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapRow(rs));
                }
            }
            return rows;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to query player_inventory by player", e);
        }
    }

    /**
     * 统计某玩家的背包行数。
     *
     * @param playerId 玩家 ID
     * @return 行数
     */
    public int countByPlayerId(long playerId) {
        try (Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(COUNT_BY_PLAYER)) {
            ps.setLong(1, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return 0;
                }
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to count player_inventory by player", e);
        }
    }

    /** 把当前 ResultSet 行映射为背包行。 */
    private PlayerInventoryRow mapRow(ResultSet rs) throws SQLException {
        PlayerInventoryRow row = new PlayerInventoryRow();
        row.setInventoryId(rs.getLong("inventory_id"));
        row.setPlayerId(rs.getLong("player_id"));
        row.setItemId(rs.getLong("item_id"));
        row.setItemName(rs.getString("item_name"));
        row.setItemType(rs.getInt("item_type"));
        row.setQuantity(rs.getInt("quantity"));
        row.setIsEquipped(rs.getInt("is_equipped"));
        row.setCreatedAt(rs.getString("created_at"));
        return row;
    }
}
