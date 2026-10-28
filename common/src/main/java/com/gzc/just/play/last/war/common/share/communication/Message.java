package com.gzc.just.play.last.war.common.share.communication;

/**
 * 消息对象
 */
public class Message {
    
    /**
     * 消息 ID
     */
    public String id;
    
    /**
     * 消息类型
     */
    public String type;
    
    /**
     * 来源服务
     */
    public String sourceService;
    
    /**
     * 目标服务
     */
    public String targetService;
    
    /**
     * 消息载荷
     */
    public Object payload;
    
    /**
     * 时间戳
     */
    public long timestamp;
    
    /**
     * 是否为请求消息
     */
    public boolean request = false;
    
    /**
     * 所响应的消息 ID（当本消息为响应消息时）
     */
    public String responseTo;
    
    /**
     * 消息元数据
     */
    public java.util.Map<String, Object> metadata;
}