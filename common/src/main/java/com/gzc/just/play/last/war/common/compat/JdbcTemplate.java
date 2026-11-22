package com.gzc.just.play.last.war.common.compat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

/**
 * 轻量 JDBC 模板（无 Spring 依赖的自有等价类型，内部仅用 {@code java.sql}）。
 *
 * <p>覆盖本工程实际调用的 {@code execute} / {@code update} / {@code query} /
 * {@code queryForObject} / {@code queryForList} 语义，令业务仓储源码无需改写即可脱离
 * {@code Spring JdbcTemplate}。
 */
public class JdbcTemplate {

    private DataSource dataSource;

    /** 构造空模板，需随后调用 {@link #setDataSource(DataSource)}。 */
    public JdbcTemplate() {
    }

    /**
     * 构造带数据源的模板。
     *
     * @param source 数据源
     */
    public JdbcTemplate(DataSource source) {
        this.dataSource = source;
    }

    /**
     * 设置数据源。
     *
     * @param source 数据源
     */
    public void setDataSource(DataSource source) {
        this.dataSource = source;
    }

    /** @return 当前数据源 */
    public DataSource getDataSource() {
        return dataSource;
    }

    /**
     * 执行 DDL / PRAGMA 等无结果集语句。
     *
     * @param sql 待执行 SQL
     */
    public void execute(String sql) {
        try (Connection connection = requireDataSource().getConnection();
            Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC execute failed: " + sql, e);
        }
    }

    /**
     * 执行带占位符参数的更新。
     *
     * @param sql 更新 SQL
     * @param args 占位符参数
     * @return 影响行数
     */
    public int update(String sql, Object... args) {
        try (Connection connection = requireDataSource().getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC update failed: " + sql, e);
        }
    }

    /**
     * 由创建器构造预编译语句并执行更新。
     *
     * @param creator 预编译语句创建器
     * @return 影响行数
     */
    public int update(PreparedStatementCreator creator) {
        try (Connection connection = requireDataSource().getConnection()) {
            PreparedStatement statement = creator.createPreparedStatement(connection);
            try {
                return statement.executeUpdate();
            } finally {
                statement.close();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC update by creator failed", e);
        }
    }

    /**
     * 由创建器构造插入语句并回填生成主键。
     *
     * @param creator 预编译语句创建器
     * @param keyHolder 生成主键持有器
     * @return 影响行数
     */
    public int update(PreparedStatementCreator creator, KeyHolder keyHolder) {
        try (Connection connection = requireDataSource().getConnection()) {
            PreparedStatement statement = creator.createPreparedStatement(connection);
            int rows;
            try {
                rows = statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        Object key = keys.getObject(1);
                        if (key instanceof Number number) {
                            keyHolder.setKey(number);
                        }
                    }
                }
            } finally {
                statement.close();
            }
            return rows;
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC insert with generated keys failed", e);
        }
    }

    /**
     * 按行映射器查询列表。
     *
     * @param sql 查询 SQL
     * @param mapper 行映射器
     * @param args 占位符参数
     * @param <T> 结果类型
     * @return 映射结果列表
     */
    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        List<T> result = new ArrayList<>();
        try (Connection connection = requireDataSource().getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet rs = statement.executeQuery()) {
                int rowNum = 0;
                while (rs.next()) {
                    result.add(mapper.mapRow(rs, rowNum));
                    rowNum++;
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC query failed: " + sql, e);
        }
        return result;
    }

    /**
     * 按行映射器查询列表（无占位符参数）。
     *
     * @param sql 查询 SQL
     * @param mapper 行映射器
     * @param <T> 结果类型
     * @return 映射结果列表
     */
    public <T> List<T> query(String sql, RowMapper<T> mapper) {
        return query(sql, mapper, new Object[0]);
    }

    /**
     * 查询单列单值。
     *
     * @param sql 查询 SQL
     * @param requiredType 期望类型
     * @param args 占位符参数
     * @param <T> 结果类型
     * @return 查询结果，无结果时返回 null
     */
    public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
        try (Connection connection = requireDataSource().getConnection();
            PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return convert(rs.getObject(1), requiredType);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC queryForObject failed: " + sql, e);
        }
    }

    /**
     * 查询并以「列名 - 值」映射返回全部行。
     *
     * @param sql 查询 SQL
     * @return 行映射列表
     */
    public List<Map<String, Object>> queryForList(String sql) {
        List<Map<String, Object>> result = new ArrayList<>();
        try (Connection connection = requireDataSource().getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()) {
            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    row.put(meta.getColumnLabel(i), rs.getObject(i));
                }
                result.add(row);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("JDBC queryForList failed: " + sql, e);
        }
        return result;
    }

    private DataSource requireDataSource() {
        if (dataSource == null) {
            throw new IllegalStateException("JdbcTemplate has no DataSource configured");
        }
        return dataSource;
    }

    private void bind(PreparedStatement statement, Object[] args) throws SQLException {
        if (args == null) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            statement.setObject(i + 1, args[i]);
        }
    }

    private <T> T convert(Object value, Class<T> requiredType) {
        if (value == null) {
            return null;
        }
        if (requiredType.isInstance(value)) {
            return requiredType.cast(value);
        }
        String text = value.toString();
        Object converted;
        if (requiredType == Long.class) {
            converted = Long.parseLong(text);
        } else if (requiredType == Integer.class) {
            converted = Integer.parseInt(text);
        } else if (requiredType == Boolean.class) {
            converted = Boolean.parseBoolean(text);
        } else if (requiredType == Double.class) {
            converted = Double.parseDouble(text);
        } else {
            converted = text;
        }
        return requiredType.cast(converted);
    }
}
