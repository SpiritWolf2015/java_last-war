package com.gzc.just.play.last.war.testclient.robot;

import java.io.Serializable;
import java.util.Objects;

/**
 * 机器人客户端配置
 * 对应C++: CCClient的配置参数
 */
public class RobotClientConfig implements Serializable {
    private static final long serialVersionUID = 1L;
    
    /**
     * 机器人ID
     */
    private long robotId;
    
    /**
     * 机器人用户名
     */
    private String username;
    
    /**
     * 机器人密码
     */
    private String password;
    
    /**
     * 机器人昵称
     */
    private String nickname;
    
    /**
     * 机器人性别 (0=男, 1=女)
     */
    private int sex;
    
    /**
     * 机器人头像ID
     */
    private int headerId;
    
    /**
     * 登录服务器地址
     */
    private String loginServerHost;
    
    /**
     * 登录服务器端口
     */
    private int loginServerPort;
    
    /**
     * 平台ID
     */
    private int platformId;
    
    /**
     * 连接超时时间(毫秒)
     */
    private long connectionTimeout = 30000;
    
    public RobotClientConfig() {
    }
    
    public RobotClientConfig(long robotId, String username, String password, String nickname) {
        this.robotId = robotId;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
    }
    
    public long getRobotId() {
        return robotId;
    }
    
    public void setRobotId(long robotId) {
        this.robotId = robotId;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
    }
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
    
    public String getNickname() {
        return nickname;
    }
    
    public void setNickname(String nickname) {
        this.nickname = nickname;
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
    
    public String getLoginServerHost() {
        return loginServerHost;
    }
    
    public void setLoginServerHost(String loginServerHost) {
        this.loginServerHost = loginServerHost;
    }
    
    public int getLoginServerPort() {
        return loginServerPort;
    }
    
    public void setLoginServerPort(int loginServerPort) {
        this.loginServerPort = loginServerPort;
    }
    
    public int getPlatformId() {
        return platformId;
    }
    
    public void setPlatformId(int platformId) {
        this.platformId = platformId;
    }
    
    public long getConnectionTimeout() {
        return connectionTimeout;
    }
    
    public void setConnectionTimeout(long connectionTimeout) {
        this.connectionTimeout = connectionTimeout;
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        RobotClientConfig config = (RobotClientConfig) o;
        return robotId == config.robotId &&
                sex == config.sex &&
                headerId == config.headerId &&
                loginServerPort == config.loginServerPort &&
                platformId == config.platformId &&
                Objects.equals(username, config.username) &&
                Objects.equals(password, config.password) &&
                Objects.equals(nickname, config.nickname) &&
                Objects.equals(loginServerHost, config.loginServerHost);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(robotId, username, password, nickname, sex, headerId, 
                            loginServerHost, loginServerPort, platformId);
    }
    
    @Override
    public String toString() {
        return "RobotClientConfig{" +
                "robotId=" + robotId +
                ", username='" + username + '\'' +
                ", nickname='" + nickname + '\'' +
                ", sex=" + sex +
                ", headerId=" + headerId +
                ", loginServerHost='" + loginServerHost + '\'' +
                ", loginServerPort=" + loginServerPort +
                ", platformId=" + platformId +
                '}';
    }
}
