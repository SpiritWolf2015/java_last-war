package com.gzc.just.play.last.war.common.share.config;

import java.util.Properties;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.compat.DriverManagerDataSource;

/**
 * SQLite数据源配置
 * 为All-in-One开发模式提供SQLite数据库支持
 */
public class SQLiteDataSourceConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(SQLiteDataSourceConfig.class);

    private String databasePath;

    private boolean showSql;

    private boolean formatSql;

    /**
     * SQLite数据源配置
     */
    public DataSource dataSource() {
        LOGGER.info("init SQLite db,db file path: {}", databasePath);

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.sqlite.JDBC");
        dataSource.setUrl("jdbc:sqlite:" + databasePath);

        // SQLite连接属性
        Properties connectionProperties = new Properties();
        connectionProperties.setProperty("foreign_keys", "true");
        connectionProperties.setProperty("journal_mode", "WAL");
        connectionProperties.setProperty("synchronous", "NORMAL");

        dataSource.setConnectionProperties(connectionProperties);

        return dataSource;
    }

            /**
     * 初始化数据库
     */
    public SQLiteDatabaseInitializer databaseInitializer() {
        return new SQLiteDatabaseInitializer();
    }

}
