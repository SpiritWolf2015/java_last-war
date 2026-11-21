package com.gzc.just.play.last.war.common.share.data;

/** 数据库类型枚举。 */
public enum DatabaseType {
    MYSQL("MySQL"), SQLITE("SQLite");

    private final String name;

    DatabaseType(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
