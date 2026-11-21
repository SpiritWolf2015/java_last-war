package com.gzc.just.play.last.war.common.share.config;

/** 环境检测器：根据 activeProfile 判断开发 / 生产环境。 */
public class EnvironmentDetector {

    private String activeProfile;

    public boolean isDevelopment() {
        return "dev-all-in-one".equals(activeProfile);
    }

    public boolean isProduction() {
        return "prod".equals(activeProfile);
    }

    public String getActiveProfile() {
        return activeProfile;
    }

    public void setActiveProfile(String activeProfile) {
        this.activeProfile = activeProfile;
    }
}
