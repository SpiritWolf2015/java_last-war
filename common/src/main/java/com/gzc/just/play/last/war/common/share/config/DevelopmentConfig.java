package com.gzc.just.play.last.war.common.share.config;

/** 开发环境配置值对象。 */
public class DevelopmentConfig {

    private String databaseType;

    private String cacheType;

    private boolean singleProcessMode;

    public String getDatabaseType() {
        return databaseType;
    }

    public void setDatabaseType(String databaseType) {
        this.databaseType = databaseType;
    }

    public String getCacheType() {
        return cacheType;
    }

    public void setCacheType(String cacheType) {
        this.cacheType = cacheType;
    }

    public boolean isSingleProcessMode() {
        return singleProcessMode;
    }

    public void setSingleProcessMode(boolean singleProcessMode) {
        this.singleProcessMode = singleProcessMode;
    }
}
