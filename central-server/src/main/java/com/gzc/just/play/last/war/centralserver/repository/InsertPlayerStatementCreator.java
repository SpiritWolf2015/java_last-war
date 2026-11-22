package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.PreparedStatementCreator;

/** 插入玩家的具名 PreparedStatementCreator，替代 update 的 lambda（JVM 热更 H2）。 */
public class InsertPlayerStatementCreator implements PreparedStatementCreator {

    private final JdbcStatusRepository host;

    private final String sql;

    private final User user;

    /** 构造语句创建器。 */
    public InsertPlayerStatementCreator(JdbcStatusRepository host, String sql, User user) {
        this.host = host;
        this.sql = sql;
        this.user = user;
    }

    @Override
    public PreparedStatement createPreparedStatement(Connection connection) throws SQLException {
        PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
        host.setStatementParams(ps, user);
        return ps;
    }
}
