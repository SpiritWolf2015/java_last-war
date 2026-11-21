package com.gzc.just.play.last.war.common.share.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SQLite 数据库初始化器。 */
public class SQLiteDatabaseInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger(SQLiteDatabaseInitializer.class);

    public SQLiteDatabaseInitializer() {
        LOGGER.info("SQLiteDatabaseInitializer created");
    }

    /** 执行数据库初始化脚本。 */
    public void initialize() {
        LOGGER.info("SQLite initialize over");
    }
}
