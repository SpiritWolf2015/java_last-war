package com.gzc.just.play.last.war.common.share.distributed;

import java.util.Map;

/**
 * 服务器实例信息
 */
public class ServerInstance {
    
    /**
     * 实例 ID（唯一标识）
     */
    private String instanceId;
    
    /**
     * 服务名
     */
    private String serviceName;
    
    /**
     * 主机地址
     */
    private String host;
    
    /**
     * 端口号
     */
    private int port;
    
    /**
     * 元数据信息
     */
    private Map<String, String> metadata;
    
    /**
     * 注册时间
     */
    private long registrationTime;
    
    public ServerInstance() {
    }
    
    public ServerInstance(String instanceId, String serviceName, String host, int port) {
        this.instanceId = instanceId;
        this.serviceName = serviceName;
        this.host = host;
        this.port = port;
        this.registrationTime = System.currentTimeMillis();
    }
    
    public ServerInstance(String instanceId, String serviceName, String host, int port, Map<String, String> metadata) {
        this.instanceId = instanceId;
        this.serviceName = serviceName;
        this.host = host;
        this.port = port;
        this.metadata = metadata;
        this.registrationTime = System.currentTimeMillis();
    }
    
    public String getInstanceId() {
        return instanceId;
    }
    
    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }
    
    public String getServiceName() {
        return serviceName;
    }
    
    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }
    
    public String getHost() {
        return host;
    }
    
    public void setHost(String host) {
        this.host = host;
    }
    
    public int getPort() {
        return port;
    }
    
    public void setPort(int port) {
        this.port = port;
    }
    
    public Map<String, String> getMetadata() {
        return metadata;
    }
    
    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }
    
    public long getRegistrationTime() {
        return registrationTime;
    }
    
    public void setRegistrationTime(long registrationTime) {
        this.registrationTime = registrationTime;
    }
    
    /**
     * 获取服务地址
     */
    public String getAddress() {
        return host + ":" + port;
    }
    
    /**
     * 获取服务 URI
     */
    public String getUri() {
        return "http://" + getAddress();
    }
}