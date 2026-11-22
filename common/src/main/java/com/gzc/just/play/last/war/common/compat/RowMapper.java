package com.gzc.just.play.last.war.common.compat;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 行映射器（无 Spring 依赖的自有等价类型）。
 *
 * @param <T> 映射结果类型
 */
public interface RowMapper<T> {

    /**
     * 映射结果集当前行。
     *
     * @param rs 结果集
     * @param rowNum 当前行号（从 0 开始）
     * @return 映射后的对象
     * @throws SQLException 读取结果集失败
     */
    T mapRow(ResultSet rs, int rowNum) throws SQLException;
}
