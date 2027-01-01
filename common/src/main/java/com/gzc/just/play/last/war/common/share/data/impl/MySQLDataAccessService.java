package com.gzc.just.play.last.war.common.share.data.impl;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.ProcessConfigFactoryDao;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.DatabaseType;
import com.gzc.just.play.last.war.common.share.data.TransactionalOperation;
import com.gzc.just.play.last.war.common.share.data.page.Page;
import com.gzc.just.play.last.war.common.share.data.page.PageImpl;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;

/**
 * CLUSTER 形态的 MySQL 原生 JDBC 数据访问实现。
 *
 * <p>覆盖 {@link DataAccessService} 全部方法，用 {@code jakarta.persistence} 注解把实体映射到表，
 * 连接参数在构造期从 {@link ServerConfig} 快照读取，连接 SHALL 懒获取（构造期不连库）。
 * 连接失败 SHALL 抛运行时异常，SHALL NOT 静默返回空集合 / 0 / null（A4）。
 */
public class MySQLDataAccessService implements DataAccessService, ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MySQLDataAccessService.class);

    private final String jdbcUrl;

    private final String username;

    private final String password;

    private final ThreadLocal<Connection> transactionConnection = new ThreadLocal<>();

    /** 用默认配置构造，供可控门禁使用（构造期不触网）。 */
    public MySQLDataAccessService(ProcessConfigFactoryDao processConfigFactoryDao) {
        this(processConfigFactoryDao.serverConfig(Collections.emptyMap()));
    }

    /**
     * 从启动配置快照构造。
     *
     * @param config 启动配置快照
     */
    public MySQLDataAccessService(ServerConfig config) {
        ServerConfigXml xml = StartupComponent.create().serverConfigXml();
        String url = xml.textConfig(config, "spring.datasource.url", "");
        if (url.isEmpty()) {
            String host = xml.textConfig(config, "db.host", "localhost");
            int port = xml.intConfig(config, "db.port", 3306);
            String name = xml.textConfig(config, "db.name", "lastwar");
            url = "jdbc:mysql://" + host + ":" + port + "/" + name;
        }
        this.jdbcUrl = url;
        this.username = xml.textConfig(config, "spring.datasource.username", "");
        this.password = xml.textConfig(config, "spring.datasource.password", "");
        LOGGER.info("MySQL data access service created, jdbcUrl={}", jdbcUrl);
    }

    /**
     * 查询构造期解析出的JDBC URL，供可控门禁与运维诊断使用。
     *
     * @return JDBC URL
     */
    public String getJdbcUrl() {
        return jdbcUrl;
    }

    /**
     * 查询构造期解析出的用户名，供可控门禁与运维诊断使用。
     *
     * @return 用户名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 查询构造期解析出的密码，供可控门禁与运维诊断使用。
     *
     * @return 密码
     */
    public String getPassword() {
        return password;
    }

    @Override
    public <T, I extends Serializable> Optional<T> findById(Class<T> entityClass, I id) {
        Field idField = requireId(entityClass);
        String sql = "SELECT * FROM `" + tableName(entityClass) + "` WHERE `" + columnName(idField) + "` = ?";
        List<T> rows = queryForList(sql, entityClass, id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public <T> T save(T entity) {
        Class<?> type = entity.getClass();
        Field idField = requireId(type);
        Object idValue = readField(entity, idField);
        boolean insert = idValue == null
            || (idValue instanceof Number && ((Number) idValue).longValue() == 0L);
        if (insert) {
            return insertEntity(entity, type, idField, false, null);
        }
        if (countById(type, idField, idValue) > 0L) {
            return updateEntity(entity, type, idField, idValue);
        }
        return insertEntity(entity, type, idField, true, idValue);
    }

    @Override
    public <T> List<T> saveAll(Iterable<T> entities) {
        List<T> saved = new ArrayList<>();
        for (T entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public <T> void delete(T entity) {
        Class<?> type = entity.getClass();
        Field idField = requireId(type);
        Object idValue = readField(entity, idField);
        executeUpdate("DELETE FROM `" + tableName(type) + "` WHERE `" + columnName(idField) + "` = ?", idValue);
    }

    @Override
    public <I extends Serializable> void deleteById(Class<?> entityClass, I id) {
        Field idField = requireId(entityClass);
        executeUpdate("DELETE FROM `" + tableName(entityClass) + "` WHERE `" + columnName(idField) + "` = ?", id);
    }

    @Override
    public <T> List<T> findAll(Class<T> entityClass) {
        return queryForList("SELECT * FROM `" + tableName(entityClass) + "`", entityClass);
    }

    @Override
    public <T> Page<T> findAll(Class<T> entityClass, Pageable pageable) {
        long total = count(entityClass);
        String sql = "SELECT * FROM `" + tableName(entityClass) + "`";
        if (pageable.isPaged()) {
            sql += " LIMIT " + pageable.getPageSize() + " OFFSET " + pageable.getOffset();
        }
        return new PageImpl<>(queryForList(sql, entityClass), pageable, total);
    }

    @Override
    public <T, I extends Serializable> List<T> findAllById(Class<T> entityClass, Iterable<I> ids) {
        Field idField = requireId(entityClass);
        StringBuilder placeholders = new StringBuilder();
        List<Object> values = new ArrayList<>();
        for (I id : ids) {
            if (placeholders.length() > 0) {
                placeholders.append(", ");
            }
            placeholders.append('?');
            values.add(id);
        }
        if (values.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = "SELECT * FROM `" + tableName(entityClass) + "` WHERE `"
            + columnName(idField) + "` IN (" + placeholders + ")";
        return queryForList(sql, entityClass, values.toArray());
    }

    @Override
    public <T, I extends Serializable> boolean existsById(Class<T> entityClass, I id) {
        return countById(entityClass, requireId(entityClass), id) > 0L;
    }

    @Override
    public <T> long count(Class<T> entityClass) {
        String sql = "SELECT COUNT(*) FROM `" + tableName(entityClass) + "`";
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new IllegalStateException("MySQL count failed: " + sql, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    @Override
    public <T> List<T> executeQuery(String query, Class<T> resultClass, Object... params) {
        return queryForList(query, resultClass, params);
    }

    @Override
    public int executeUpdate(String updateQuery, Object... params) {
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(updateQuery)) {
            bind(statement, params);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("MySQL update failed: " + updateQuery, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    @Override
    public void beginTransaction() {
        if (transactionConnection.get() != null) {
            return;
        }
        try {
            Class.forName(DataImplConsts.DRIVER);
            Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
            connection.setAutoCommit(false);
            transactionConnection.set(connection);
        } catch (ClassNotFoundException | SQLException e) {
            throw new IllegalStateException("Failed to begin MySQL transaction", e);
        }
    }

    @Override
    public void commitTransaction() {
        Connection connection = transactionConnection.get();
        if (connection == null) {
            return;
        }
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to commit MySQL transaction", e);
        } finally {
            releaseTransaction(connection);
        }
    }

    @Override
    public void rollbackTransaction() {
        Connection connection = transactionConnection.get();
        if (connection == null) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to rollback MySQL transaction", e);
        } finally {
            releaseTransaction(connection);
        }
    }

    @Override
    public <T> T executeInTransaction(TransactionalOperation<T> operation) {
        beginTransaction();
        try {
            T result = operation.execute();
            commitTransaction();
            return result;
        } catch (RuntimeException e) {
            rollbackTransaction();
            throw e;
        }
    }

    @Override
    public DatabaseType getDatabaseType() {
        return DatabaseType.MYSQL;
    }

    /** 按主键统计记录数，供 save 判定插入 / 更新。 */
    private long countById(Class<?> type, Field idField, Object idValue) {
        String sql = "SELECT COUNT(*) FROM `" + tableName(type) + "` WHERE `" + columnName(idField) + "` = ?";
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, idValue);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("MySQL count by id failed: " + sql, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    /** 插入实体，includeId 为 true 时把显式主键一并写入。 */
    private <T> T insertEntity(T entity, Class<?> type, Field idField, boolean includeId, Object idValue) {
        StringBuilder columns = new StringBuilder();
        StringBuilder placeholders = new StringBuilder();
        List<Field> insertFields = new ArrayList<>();
        for (Field field : mappedFields(type)) {
            if (!includeId && field.equals(idField)) {
                continue;
            }
            if (columns.length() > 0) {
                columns.append(", ");
                placeholders.append(", ");
            }
            columns.append('`').append(columnName(field)).append('`');
            placeholders.append('?');
            insertFields.add(field);
        }
        String sql = "INSERT INTO `" + tableName(type) + "` (" + columns + ") VALUES (" + placeholders + ")";
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            Object[] values = new Object[insertFields.size()];
            for (int i = 0; i < insertFields.size(); i++) {
                values[i] = readField(entity, insertFields.get(i));
            }
            bind(statement, values);
            statement.executeUpdate();
            if (!includeId) {
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        idField.setAccessible(true);
                        idField.set(entity, convert(keys.getObject(1), idField.getType()));
                    }
                }
            }
            return entity;
        } catch (SQLException | ReflectiveOperationException e) {
            throw new IllegalStateException("MySQL insert failed: " + sql, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    /** 按主键更新实体的全部非主键字段。 */
    private <T> T updateEntity(T entity, Class<?> type, Field idField, Object idValue) {
        StringBuilder assignments = new StringBuilder();
        List<Field> updateFields = new ArrayList<>();
        for (Field field : mappedFields(type)) {
            if (field.equals(idField)) {
                continue;
            }
            if (assignments.length() > 0) {
                assignments.append(", ");
            }
            assignments.append('`').append(columnName(field)).append("` = ?");
            updateFields.add(field);
        }
        String sql = "UPDATE `" + tableName(type) + "` SET " + assignments
            + " WHERE `" + columnName(idField) + "` = ?";
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            Object[] values = new Object[updateFields.size() + 1];
            for (int i = 0; i < updateFields.size(); i++) {
                values[i] = readField(entity, updateFields.get(i));
            }
            values[updateFields.size()] = idValue;
            bind(statement, values);
            statement.executeUpdate();
            return entity;
        } catch (SQLException e) {
            throw new IllegalStateException("MySQL update failed: " + sql, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    /** 执行查询并把 ResultSet 映射为实体或标量列表。 */
    private <T> List<T> queryForList(String sql, Class<T> resultClass, Object... params) {
        Connection connection = openConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet rs = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(mapRow(rs, resultClass));
                }
                return result;
            }
        } catch (SQLException | ReflectiveOperationException e) {
            throw new IllegalStateException("MySQL query failed: " + sql, e);
        } finally {
            closeIfOwned(connection);
        }
    }

    /** 把单行结果映射为实体或标量值。 */
    @SuppressWarnings("unchecked")
    private <T> T mapRow(ResultSet rs, Class<T> resultClass) throws SQLException, ReflectiveOperationException {
        if (isScalar(resultClass)) {
            return (T) readScalar(rs.getObject(1), resultClass);
        }
        T instance = resultClass.getDeclaredConstructor().newInstance();
        ResultSetMetaData meta = rs.getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            Field field = findField(resultClass, meta.getColumnLabel(i));
            if (field == null) {
                continue;
            }
            field.setAccessible(true);
            field.set(instance, convert(rs.getObject(i), field.getType()));
        }
        return instance;
    }

    /** 判断是否为可以直接取首列的标量类型。 */
    private boolean isScalar(Class<?> type) {
        return type == String.class || Number.class.isAssignableFrom(type) || type == Boolean.class
            || type.isEnum() || type == java.util.Date.class;
    }

    /** 把 JDBC 单列值转换为目标标量类型。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object readScalar(Object value, Class<?> resultClass) {
        if (value == null) {
            return null;
        }
        if (resultClass.isInstance(value)) {
            return value;
        }
        String text = String.valueOf(value);
        if (resultClass == String.class) {
            return text;
        }
        if (resultClass == Long.class) {
            return Long.valueOf(text);
        }
        if (resultClass == Integer.class) {
            return Integer.valueOf(text);
        }
        if (resultClass == Double.class) {
            return Double.valueOf(text);
        }
        if (resultClass == Boolean.class) {
            return Boolean.valueOf(text);
        }
        if (resultClass.isEnum()) {
            return Enum.valueOf((Class<? extends Enum>) rawEnumClass(resultClass), text);
        }
        throw new IllegalStateException("Unsupported scalar result type: " + resultClass.getName());
    }

    /** 取得枚举的原始 Class，供 Enum.valueOf 使用。 */
    private Class rawEnumClass(Class<?> enumClass) {
        return enumClass;
    }

    /** 把 JDBC 值转换为实体字段类型。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object convert(Object value, Class<?> target) {
        if (value == null || target.isInstance(value)) {
            return value;
        }
        if (target.isEnum()) {
            return Enum.valueOf((Class<? extends Enum>) rawEnumClass(target), String.valueOf(value));
        }
        if (target == LocalDateTime.class && value instanceof Timestamp) {
            return ((Timestamp) value).toLocalDateTime();
        }
        if ((target == Long.class || target == long.class) && value instanceof Number) {
            return ((Number) value).longValue();
        }
        if ((target == Integer.class || target == int.class) && value instanceof Number) {
            return ((Number) value).intValue();
        }
        if ((target == Double.class || target == double.class) && value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (target == Boolean.class || target == boolean.class) {
            return Boolean.valueOf(String.valueOf(value));
        }
        if (target == String.class) {
            return String.valueOf(value);
        }
        return value;
    }

    /** 按列名（忽略大小写与下划线）查找可映射字段。 */
    private Field findField(Class<?> type, String columnLabel) {
        String normalized = columnLabel.replace("_", "").toLowerCase(Locale.ROOT);
        for (Field field : mappedFields(type)) {
            String column = columnName(field).replace("_", "").toLowerCase(Locale.ROOT);
            if (column.equals(normalized)) {
                return field;
            }
        }
        return null;
    }

    /** 收集实体及其父类上的可持久化字段。 */
    private List<Field> mappedFields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            Field[] declared = current.getDeclaredFields();
            for (int i = 0; i < declared.length; i++) {
                Field field = declared[i];
                if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())) {
                    continue;
                }
                if (field.isAnnotationPresent(Transient.class)) {
                    continue;
                }
                result.add(field);
            }
            current = current.getSuperclass();
        }
        return result;
    }

    /** 取实体主键字段，缺失时报错（SHALL NOT 静默降级）。 */
    private Field requireId(Class<?> type) {
        for (Field field : mappedFields(type)) {
            if (field.isAnnotationPresent(Id.class)) {
                return field;
            }
        }
        for (Field field : mappedFields(type)) {
            if ("id".equals(field.getName())) {
                return field;
            }
        }
        throw new IllegalStateException("Entity has no id field: " + type.getName());
    }

    /** 取实体表名。 */
    private String tableName(Class<?> type) {
        Table table = type.getAnnotation(Table.class);
        if (table != null && !table.name().isEmpty()) {
            return table.name();
        }
        return snakeCase(type.getSimpleName());
    }

    /** 取字段列名。 */
    private String columnName(Field field) {
        Column column = field.getAnnotation(Column.class);
        if (column != null && !column.name().isEmpty()) {
            return column.name();
        }
        return snakeCase(field.getName());
    }

    /** 驼峰转下划线命名。 */
    private String snakeCase(String name) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    builder.append('_');
                }
                builder.append(Character.toLowerCase(c));
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /** 读取字段值并转换为 JDBC 可绑定类型。 */
    private Object readField(Object entity, Field field) {
        field.setAccessible(true);
        try {
            Object value = field.get(entity);
            if (value instanceof Enum) {
                return ((Enum<?>) value).name();
            }
            if (value instanceof LocalDateTime) {
                return Timestamp.valueOf((LocalDateTime) value);
            }
            return value;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to read field: " + field.getName(), e);
        }
    }

    /** 按序绑定 PreparedStatement 参数。 */
    private void bind(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value instanceof Enum) {
                value = ((Enum<?>) value).name();
            } else if (value instanceof LocalDateTime) {
                value = Timestamp.valueOf((LocalDateTime) value);
            }
            statement.setObject(i + 1, value);
        }
    }

    /** 打开连接，事务中复用当前线程持有的连接。 */
    private Connection openConnection() {
        Connection existing = transactionConnection.get();
        if (existing != null) {
            return existing;
        }
        try {
            Class.forName(DataImplConsts.DRIVER);
            return DriverManager.getConnection(jdbcUrl, username, password);
        } catch (ClassNotFoundException | SQLException e) {
            throw new IllegalStateException("Failed to open MySQL connection: " + jdbcUrl, e);
        }
    }

    /** 关闭非事务连接。 */
    private void closeIfOwned(Connection connection) {
        if (connection == transactionConnection.get()) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException e) {
            LOGGER.warn("Failed to close MySQL connection", e);
        }
    }

    /** 释放事务连接。 */
    private void releaseTransaction(Connection connection) {
        transactionConnection.remove();
        try {
            connection.setAutoCommit(true);
            connection.close();
        } catch (SQLException e) {
            LOGGER.warn("Failed to release MySQL transaction connection", e);
        }
    }
}
