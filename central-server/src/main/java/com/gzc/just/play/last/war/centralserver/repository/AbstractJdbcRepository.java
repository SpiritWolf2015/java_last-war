package com.gzc.just.play.last.war.centralserver.repository;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.sql.Connection;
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
import javax.sql.DataSource;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.compat.RowMapper;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.common.share.data.page.Page;
import com.gzc.just.play.last.war.common.share.data.page.PageImpl;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/**
 * central 12 个仓储的通用原生 JDBC 基类：实现 {@link CrudRepository} 全部标准方法。
 *
 * <p>用 {@code jakarta.persistence} 注解把实体映射到表，自身实现 {@link RowMapper}，
 * SHALL NOT 用 lambda / 匿名类 / 嵌套类型（A10）；连接由 {@link JdbcTemplate} 提供，
 * SHALL NOT 引入第二套装配入口。
 *
 * @param <T> 实体类型
 * @param <I> 主键类型
 */
public abstract class AbstractJdbcRepository<T, I> implements CrudRepository<T, I>, RowMapper<T>, ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractJdbcRepository.class);

    protected final JdbcTemplate jdbcTemplate;

    private final Class<T> entityType;

    private final String table;

    private final Field idField;

    private final String idColumn;

    private final List<Field> fields;

    /**
     * 构造通用仓储。
     *
     * @param jdbcTemplate JDBC 模板
     * @param entityType 实体类型
     */
    protected AbstractJdbcRepository(JdbcTemplate jdbcTemplate, Class<T> entityType) {
        this.jdbcTemplate = jdbcTemplate;
        this.entityType = entityType;
        this.table = resolveTable(entityType);
        this.fields = collectFields(entityType);
        this.idField = resolveId(entityType);
        this.idColumn = columnName(idField);
    }

    @Override
    public T mapRow(ResultSet rs, int rowNum) throws SQLException {
        try {
            T instance = entityType.getDeclaredConstructor().newInstance();
            ResultSetMetaData meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                Field field = findField(meta.getColumnLabel(i));
                if (field == null) {
                    continue;
                }
                field.setAccessible(true);
                field.set(instance, fromJdbc(rs.getObject(i), field.getType()));
            }
            return instance;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to map row for " + entityType.getName(), e);
        }
    }

    @Override
    public <S extends T> S save(S entity) {
        Object idValue = readField(entity, idField);
        boolean insert = idValue == null
            || (idValue instanceof Number && ((Number) idValue).longValue() == 0L);
        if (insert) {
            insertEntity(entity, false, null);
            return entity;
        }
        if (countById(idValue) > 0L) {
            updateEntity(entity, idValue);
        } else {
            insertEntity(entity, true, idValue);
        }
        return entity;
    }

    @Override
    public <S extends T> List<S> saveAll(Iterable<S> entities) {
        List<S> saved = new ArrayList<>();
        for (S entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public Optional<T> findById(I id) {
        return queryOne("SELECT * FROM `" + table + "` WHERE `" + idColumn + "` = ?", id);
    }

    @Override
    public boolean existsById(I id) {
        return countById(id) > 0L;
    }

    @Override
    public List<T> findAll() {
        return query("SELECT * FROM `" + table + "`");
    }

    @Override
    public List<T> findAllById(Iterable<I> ids) {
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
        return query("SELECT * FROM `" + table + "` WHERE `" + idColumn + "` IN ("
            + placeholders + ")", values.toArray());
    }

    @Override
    public long count() {
        Long value = queryScalar("SELECT COUNT(*) FROM `" + table + "`", Long.class);
        return value == null ? 0L : value;
    }

    @Override
    public void deleteById(I id) {
        update("DELETE FROM `" + table + "` WHERE `" + idColumn + "` = ?", id);
    }

    @Override
    public void delete(T entity) {
        deleteById(castId(readField(entity, idField)));
    }

    @Override
    public void deleteAll(Iterable<? extends T> entities) {
        for (T entity : entities) {
            delete(entity);
        }
    }

    @Override
    public void deleteAll() {
        update("DELETE FROM `" + table + "`");
    }

    @Override
    public void deleteAllById(Iterable<? extends I> ids) {
        for (I id : ids) {
            deleteById(id);
        }
    }

    @Override
    public void flush() {
        LOGGER.debug("Flush is a no-op without a JPA first-level cache");
    }

    @Override
    public <S extends T> S saveAndFlush(S entity) {
        return save(entity);
    }

    @Override
    public T getById(I id) {
        Optional<T> found = findById(id);
        if (found.isEmpty()) {
            throw new IllegalStateException("Entity not found: " + table + "#" + id);
        }
        return found.get();
    }

    @Override
    public Page<T> findAll(Pageable pageable) {
        long total = count();
        String sql = "SELECT * FROM `" + table + "`";
        if (pageable.isPaged()) {
            sql += " LIMIT " + pageable.getPageSize() + " OFFSET " + pageable.getOffset();
        }
        return new PageImpl<>(query(sql), pageable, total);
    }

    /** @return 实体映射的表名，供子类拼装自定义 SQL */
    protected String table() {
        return table;
    }

    /** @return 主键列名，供子类拼装自定义 SQL */
    protected String idColumn() {
        return idColumn;
    }

    /** 执行实体查询。 */
    protected List<T> query(String sql, Object... args) {
        return jdbcTemplate.query(sql, this, args);
    }

    /** 查询单条实体。 */
    protected Optional<T> queryOne(String sql, Object... args) {
        List<T> rows = query(sql, args);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** 查询标量值。 */
    protected <R> R queryScalar(String sql, Class<R> requiredType, Object... args) {
        return jdbcTemplate.queryForObject(sql, requiredType, args);
    }

    /** 执行更新 / 删除。 */
    protected int update(String sql, Object... args) {
        return jdbcTemplate.update(sql, args);
    }

    /** 按主键统计记录数。 */
    private long countById(Object idValue) {
        Long value = queryScalar("SELECT COUNT(*) FROM `" + table + "` WHERE `"
            + idColumn + "` = ?", Long.class, idValue);
        return value == null ? 0L : value;
    }

    /** 插入实体，includeId 为 true 时把显式主键一并写入。 */
    private void insertEntity(T entity, boolean includeId, Object idValue) {
        StringBuilder columns = new StringBuilder();
        StringBuilder placeholders = new StringBuilder();
        List<Field> insertFields = new ArrayList<>();
        for (Field field : fields) {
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
        String sql = "INSERT INTO `" + table + "` (" + columns + ") VALUES (" + placeholders + ")";
        DataSource dataSource = jdbcTemplate.getDataSource();
        try (Connection connection = dataSource.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < insertFields.size(); i++) {
                statement.setObject(i + 1, toJdbc(readField(entity, insertFields.get(i))));
            }
            statement.executeUpdate();
            if (!includeId) {
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (keys.next()) {
                        idField.setAccessible(true);
                        idField.set(entity, fromJdbc(keys.getObject(1), idField.getType()));
                    }
                }
            }
        } catch (SQLException | ReflectiveOperationException e) {
            throw new IllegalStateException("JDBC insert failed: " + sql, e);
        }
    }

    /** 按主键更新全部非主键字段。 */
    private void updateEntity(T entity, Object idValue) {
        StringBuilder assignments = new StringBuilder();
        List<Field> updateFields = new ArrayList<>();
        for (Field field : fields) {
            if (field.equals(idField)) {
                continue;
            }
            if (assignments.length() > 0) {
                assignments.append(", ");
            }
            assignments.append('`').append(columnName(field)).append("` = ?");
            updateFields.add(field);
        }
        String sql = "UPDATE `" + table + "` SET " + assignments + " WHERE `" + idColumn + "` = ?";
        Object[] values = new Object[updateFields.size() + 1];
        for (int i = 0; i < updateFields.size(); i++) {
            values[i] = toJdbc(readField(entity, updateFields.get(i)));
        }
        values[updateFields.size()] = idValue;
        update(sql, values);
    }

    /** 读取字段值。 */
    private Object readField(Object entity, Field field) {
        field.setAccessible(true);
        try {
            return field.get(entity);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to read field: " + field.getName(), e);
        }
    }

    /** 把实体字段值转换为 JDBC 可绑定类型。 */
    private Object toJdbc(Object value) {
        if (value instanceof Enum) {
            return ((Enum<?>) value).name();
        }
        if (value instanceof LocalDateTime) {
            return value.toString();
        }
        return value;
    }

    /** 把 JDBC 值转换为实体字段类型。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object fromJdbc(Object value, Class<?> target) {
        if (value == null || target.isInstance(value)) {
            return value;
        }
        if (target.isEnum()) {
            return Enum.valueOf((Class<? extends Enum>) rawEnum(target), String.valueOf(value));
        }
        if (target == LocalDateTime.class) {
            if (value instanceof Timestamp) {
                return ((Timestamp) value).toLocalDateTime();
            }
            if (value instanceof String) {
                return LocalDateTime.parse((String) value);
            }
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
        if ((target == Boolean.class || target == boolean.class)) {
            return Boolean.valueOf(String.valueOf(value));
        }
        if (target == String.class) {
            return String.valueOf(value);
        }
        return value;
    }

    /** 返回枚举的原始 Class，供 Enum.valueOf 使用。 */
    private Class rawEnum(Class<?> enumClass) {
        return enumClass;
    }

    /** 把主键值转回泛型 I。 */
    @SuppressWarnings("unchecked")
    private I castId(Object value) {
        return (I) value;
    }

    /** 按列名查找可映射字段。 */
    private Field findField(String columnLabel) {
        String normalized = columnLabel.replace("_", "").toLowerCase(Locale.ROOT);
        for (Field field : fields) {
            String column = columnName(field).replace("_", "").toLowerCase(Locale.ROOT);
            if (column.equals(normalized)) {
                return field;
            }
        }
        return null;
    }

    /** 收集实体及父类的可持久化字段。 */
    private List<Field> collectFields(Class<?> type) {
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

    /** 解析主键字段。 */
    private Field resolveId(Class<?> type) {
        for (Field field : fields) {
            if (field.isAnnotationPresent(Id.class)) {
                return field;
            }
        }
        for (Field field : fields) {
            if ("id".equals(field.getName())) {
                return field;
            }
        }
        throw new IllegalStateException("Entity has no id field: " + type.getName());
    }

    /** 解析表名。 */
    private String resolveTable(Class<?> type) {
        Table annotation = type.getAnnotation(Table.class);
        if (annotation != null && !annotation.name().isEmpty()) {
            return annotation.name();
        }
        return snakeCase(type.getSimpleName());
    }

    /** 解析列名。 */
    private String columnName(Field field) {
        Column annotation = field.getAnnotation(Column.class);
        if (annotation != null && !annotation.name().isEmpty()) {
            return annotation.name();
        }
        return snakeCase(field.getName());
    }

    /** 驼峰转下划线。 */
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
}
