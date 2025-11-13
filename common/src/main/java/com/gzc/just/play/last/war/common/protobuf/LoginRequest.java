package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Simplified login request message to match Unity client expectations.
 * This is a simplified POJO that will be serialized/deserialized appropriately.
 */
public class LoginRequest implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String username;
    private String password;
    private String deviceId;
    private int version = 1;
    
    public LoginRequest() {
        // Default constructor for deserialization
    }
    
    public LoginRequest(String username, String password, String deviceId) {
        this.username = username;
        this.password = password;
        this.deviceId = deviceId;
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
    
    public String getDeviceId() {
        return deviceId;
    }
    
    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }
    
    public int getVersion() {
        return version;
    }
    
    public void setVersion(int version) {
        this.version = version;
    }
}