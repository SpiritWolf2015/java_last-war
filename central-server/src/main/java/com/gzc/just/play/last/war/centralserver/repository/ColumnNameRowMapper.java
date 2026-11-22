package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.ResultSet;
import java.sql.SQLException;

import com.gzc.just.play.last.war.common.compat.RowMapper;

/** 读取列名列的具名 RowMapper，替代 query 的 lambda（JVM 热更 H2）。 */
public class ColumnNameRowMapper implements RowMapper<String> {

    @Override
    public String mapRow(ResultSet rs, int rowNum) throws SQLException {
        return rs.getString("name");
    }
}
