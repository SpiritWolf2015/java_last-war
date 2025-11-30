package com.gzc.just.play.last.war.common.scanner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.serializer.AutoMessageDeserializerFactory;
import jakarta.annotation.PostConstruct;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * 消息反序列化器扫描器
 * 自动扫描带有@MessageDeserializer注解的类并注册到工厂中
 */
@Component
public class MessageDeserializerScanner {
    private static final Logger logger = LoggerFactory.getLogger(MessageDeserializerScanner.class);
    
    @Autowired
    private ApplicationContext applicationContext;
    
    /**
     * 按模块名称分组的反序列化器
     */
    private Map<String, Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer>> deserializersByModule = new HashMap<>();
    
    /**
     * 全局反序列化器映射
     */
    private Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> globalDeserializers = new HashMap<>();
    
    @PostConstruct
    public void scanAndRegister() {
        logger.info("Starting message deserializer scanning...");
        
        // 获取所有带有@MessageDeserializer注解的MessageDeserializer实例
        Collection<com.gzc.just.play.last.war.common.serializer.MessageDeserializer> deserializers = 
            applicationContext.getBeansOfType(com.gzc.just.play.last.war.common.serializer.MessageDeserializer.class).values();
        
        for (com.gzc.just.play.last.war.common.serializer.MessageDeserializer deserializer : deserializers) {
            com.gzc.just.play.last.war.common.annotation.MessageDeserializer annotation = 
                deserializer.getClass().getAnnotation(com.gzc.just.play.last.war.common.annotation.MessageDeserializer.class);
            if (annotation != null) {
                registerDeserializer(deserializer, annotation);
            }
        }
        
        logger.info("Completed message deserializer scanning. Found {} deserializers.", 
                   deserializers.size());
        
        AutoMessageDeserializerFactory.registerScanner(this);
    }
    
    /**
     * 注册反序列化器
     */
    private void registerDeserializer(com.gzc.just.play.last.war.common.serializer.MessageDeserializer deserializer, 
                                com.gzc.just.play.last.war.common.annotation.MessageDeserializer annotation) {
        int messageId = annotation.messageId();
        String module = annotation.module();
        String name = annotation.name().isEmpty() ? deserializer.getClass().getSimpleName() : annotation.name();
        
        // 注册到全局映射
        com.gzc.just.play.last.war.common.serializer.MessageDeserializer existing = globalDeserializers.get(messageId);
        if (existing != null) {
            logger.warn("Overriding deserializer for messageId {}: {} -> {}", 
                       messageId, existing.getClass().getSimpleName(), name);
        }
        globalDeserializers.put(messageId, deserializer);
        
        // 注册到模块映射
        if (!module.isEmpty()) {
            Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> moduleDeserializers = 
                deserializersByModule.computeIfAbsent(module, k -> new HashMap<>());
            
            com.gzc.just.play.last.war.common.serializer.MessageDeserializer existingModule = moduleDeserializers.get(messageId);
            if (existingModule != null) {
                logger.warn("Overriding deserializer for messageId {} in module {}: {} -> {}", 
                           messageId, module, existingModule.getClass().getSimpleName(), name);
            }
            moduleDeserializers.put(messageId, deserializer);
            
            logger.debug("Registered deserializer: {} for messageId: {} in module: {}", 
                        name, messageId, module);
        } else {
            logger.debug("Registered global deserializer: {} for messageId: {}", name, messageId);
        }
    }
    
    /**
     * 获取全局反序列化器
     */
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer(int messageId) {
        return globalDeserializers.get(messageId);
    }
    
    /**
     * 获取指定模块的反序列化器
     */
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer(int messageId, String module) {
        Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> moduleDeserializers = 
            deserializersByModule.get(module);
        if (moduleDeserializers != null) {
            return moduleDeserializers.get(messageId);
        }
        return null;
    }
    
    /**
     * 获取所有全局反序列化器
     */
    public Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> getAllDeserializers() {
        return new HashMap<>(globalDeserializers);
    }
    
    /**
     * 获取指定模块的所有反序列化器
     */
    public Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> getDeserializersForModule(String module) {
        Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer> moduleDeserializers = 
            deserializersByModule.get(module);
        if (moduleDeserializers != null) {
            return new HashMap<>(moduleDeserializers);
        }
        return new HashMap<>();
    }
    
    /**
     * 获取所有模块的反序列化器
     */
    public Map<String, Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer>> getAllDeserializersByModule() {
        Map<String, Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer>> result = new HashMap<>();
        for (Map.Entry<String, Map<Integer, com.gzc.just.play.last.war.common.serializer.MessageDeserializer>> entry : deserializersByModule.entrySet()) {
            result.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        return result;
    }
}