package com.gzc.just.play.last.war.centralserver.repository;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;

import org.sqlite.SQLiteDataSource;

/** 原生 JDBC 仓储测试的 SQLite 夹具（非生产类）。 */
final class JdbcTestSupport {

    private JdbcTestSupport() {
    }

    /** 创建指向临时库文件的 SQLite 数据源。 */
    static DataSource newDataSource(Path dbPath) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbPath.toAbsolutePath());
        return dataSource;
    }

    /** 执行一条建表 DDL。 */
    static void createTable(DataSource dataSource, String ddl) {
        try (Connection conn = dataSource.getConnection();
            Statement statement = conn.createStatement()) {
            statement.execute(ddl);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create test table", e);
        }
    }
}
