package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.PreparedStatementCreator;

/** 更新玩家的具名 PreparedStatementCreator，替代 update 的 lambda（JVM 热更 H2）。 */
public class UpdatePlayerStatementCreator implements PreparedStatementCreator {

    private final JdbcStatusRepository host;

    private final String sql;

    private final User user;

    /** 构造语句创建器。 */
    public UpdatePlayerStatementCreator(JdbcStatusRepository host, String sql, User user) {
        this.host = host;
        this.sql = sql;
        this.user = user;
    }

    @Override
    public PreparedStatement createPreparedStatement(Connection connection) throws SQLException {
        PreparedStatement ps = connection.prepareStatement(sql);
        host.setStatementParams(ps, user);
        ps.setLong(40, user.getUserId());
        return ps;
    }
}
