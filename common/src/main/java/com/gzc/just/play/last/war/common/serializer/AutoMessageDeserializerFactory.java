package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 基于自动扫描的消息反序列化器工厂
 * 使用MessageDeserializerScanner获取自动注册的反序列化器
 */
@Component
public class AutoMessageDeserializerFactory extends MessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(AutoMessageDeserializerFactory.class);
    
    @Autowired
    private MessageDeserializerScanner deserializerScanner;
    
    private String moduleName;
    
    public AutoMessageDeserializerFactory() {
        // 默认模块名
        this.moduleName = "default";
    }
    
    public AutoMessageDeserializerFactory(String moduleName) {
        this.moduleName = moduleName;
    }
    
    /**
     * 设置模块名称
     */
    public void setModuleName(String moduleName) {
        this.moduleName = moduleName;
    }
    
    @Override
    public String getModuleName() {
        return moduleName;
    }
    
    @Override
    public MessageDeserializer createDeserializer(int messageId) {
        // 使用扫描器获取反序列化器
        MessageDeserializer deserializer = deserializerScanner.getDeserializer(messageId, moduleName);
        if (deserializer != null) {
            return deserializer;
        }
        
        // 如果模块级别的反序列化器不存在，尝试使用全局反序列化器
        return deserializerScanner.getDeserializer(messageId);
    }
    
    @Override
    public int[] getSupportedMessageIds() {
        Map<Integer, MessageDeserializer> deserializers = deserializerScanner.getDeserializersForModule(moduleName);
        return deserializers.keySet().stream().mapToInt(Integer::intValue).toArray();
    }
    
    @Override
    public boolean supportsMessage(int messageId) {
        Map<Integer, MessageDeserializer> deserializers = deserializerScanner.getDeserializersForModule(moduleName);
        if (deserializers.containsKey(messageId)) {
            return true;
        }
        
        // 检查全局反序列化器
        return deserializerScanner.getDeserializer(messageId) != null;
    }
    
    /**
     * 获取所有可用的反序列化器（包括模块级别和全局级别）
     */
    public Map<Integer, MessageDeserializer> getAllDeserializers() {
        Map<Integer, MessageDeserializer> result = deserializerScanner.getDeserializersForModule(moduleName);
        Map<Integer, MessageDeserializer> globalDeserializers = deserializerScanner.getAllDeserializers();
        
        // 合并全局反序列化器，但不覆盖模块级别的
        for (Map.Entry<Integer, MessageDeserializer> entry : globalDeserializers.entrySet()) {
            result.putIfAbsent(entry.getKey(), entry.getValue());
        }
        
        return result;
    }
}