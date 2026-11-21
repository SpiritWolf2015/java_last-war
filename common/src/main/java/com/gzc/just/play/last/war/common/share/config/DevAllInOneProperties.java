package com.gzc.just.play.last.war.common.share.config;

/** 开发环境配置属性。 */
public class DevAllInOneProperties {

    private boolean debugMode = true;

    private boolean resetOnStartup = false;

    private String databaseFile = "dev_data.db";

    public boolean isDebugMode() {
        return debugMode;
    }

    public void setDebugMode(boolean debugMode) {
        this.debugMode = debugMode;
    }

    public boolean isResetOnStartup() {
        return resetOnStartup;
    }

    public void setResetOnStartup(boolean resetOnStartup) {
        this.resetOnStartup = resetOnStartup;
    }

    public String getDatabaseFile() {
        return databaseFile;
    }

    public void setDatabaseFile(String databaseFile) {
        this.databaseFile = databaseFile;
    }
}
