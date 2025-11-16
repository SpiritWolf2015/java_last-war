package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Login request message - Message ID: 8193
 * Compatible with C++ server's Login message format
 */
public class LoginRequest implements Serializable {
    private int sdk = 1;
    private int platform = 1;
    private String name;
    private String passwd;
    private String ipaddress;
    private String equimentid;

    public LoginRequest() {
    }

    public LoginRequest(String name, String passwd, String equimentid) {
        this.name = name;
        this.passwd = passwd;
        this.equimentid = equimentid;
    }

    public int getSdk() {
        return sdk;
    }

    public void setSdk(int sdk) {
        this.sdk = sdk;
    }

    public int getPlatform() {
        return platform;
    }

    public void setPlatform(int platform) {
        this.platform = platform;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    // For compatibility with existing code
    public String getUsername() {
        return name;
    }

    public void setUsername(String username) {
        this.name = username;
    }

    public String getPasswd() {
        return passwd;
    }

    public void setPasswd(String passwd) {
        this.passwd = passwd;
    }

    // For compatibility with existing code
    public String getPassword() {
        return passwd;
    }

    public void setPassword(String password) {
        this.passwd = password;
    }

    public String getIpaddress() {
        return ipaddress;
    }

    public void setIpaddress(String ipaddress) {
        this.ipaddress = ipaddress;
    }

    public String getEquimentid() {
        return equimentid;
    }

    public void setEquimentid(String equimentid) {
        this.equimentid = equimentid;
    }

    // For compatibility with existing code
    public String getDeviceId() {
        return equimentid;
    }

    public void setDeviceId(String deviceId) {
        this.equimentid = deviceId;
    }
}
