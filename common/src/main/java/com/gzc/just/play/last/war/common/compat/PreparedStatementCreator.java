package com.gzc.just.play.last.war.common.compat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/** 预编译语句创建器（无 Spring 依赖的自有等价类型）。 */
public interface PreparedStatementCreator {

    /**
     * 由连接创建预编译语句。
     *
     * @param connection 数据库连接
     * @return 预编译语句
     * @throws SQLException 创建失败
     */
    PreparedStatement createPreparedStatement(Connection connection) throws SQLException;
}
