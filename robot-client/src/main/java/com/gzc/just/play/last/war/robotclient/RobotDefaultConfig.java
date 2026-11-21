package com.gzc.just.play.last.war.robotclient;

/**
 * 机器人默认配置
 */
public class RobotDefaultConfig {
    private String usernamePrefix = "test_robot";

    private String password = "123456";

    private String nicknamePrefix = "TestRobot";

    private int sex = 1;

    private int headerId = 1;

    private int platformId = 0;

    // Getter 与 Setter
    public String getUsernamePrefix() {
        return usernamePrefix;
    }

    public void setUsernamePrefix(String usernamePrefix) {
        this.usernamePrefix = usernamePrefix;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getNicknamePrefix() {
        return nicknamePrefix;
    }

    public void setNicknamePrefix(String nicknamePrefix) {
        this.nicknamePrefix = nicknamePrefix;
    }

    public int getSex() {
        return sex;
    }

    public void setSex(int sex) {
        this.sex = sex;
    }

    public int getHeaderId() {
        return headerId;
    }

    public void setHeaderId(int headerId) {
        this.headerId = headerId;
    }

    public int getPlatformId() {
        return platformId;
    }

    public void setPlatformId(int platformId) {
        this.platformId = platformId;
    }
}
