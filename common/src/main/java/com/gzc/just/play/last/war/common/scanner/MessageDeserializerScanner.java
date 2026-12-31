package com.gzc.just.play.last.war.common.scanner;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import javax.inject.Inject;

import com.google.protobuf.MessageLite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.common.serializer.DeserializeOptions;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;
import com.gzc.just.play.last.war.common.serializer.GenericProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;

/**
 * 消息反序列化器只读注册表：构造期从显式集合生成不可变索引。
 *
 * <p>配置集合由依赖图或启动壳在构造期一次性提供（{@link DeserializerConfigSource} 的实现类），
 * SHALL NOT 在运行时按类型扫描或反查容器；发布后注册表只读，业务线程可无锁访问。
 * 传统「实现 {@code MessageDeserializer} 接口的 Spring bean」注册路径已删除：
 * 全库三个实现类均由代码直接构造，不存在作为 bean 注册的实例，该路径恒为空。
 */
public final class MessageDeserializerScanner implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(MessageDeserializerScanner.class);

    /** 全局消息 ID 到反序列化器的不可变索引。 */
    private final Map<Integer, MessageDeserializer<?>> globalDeserializers;

    /** 模块名到该模块消息 ID 索引的不可变映射。 */
    private final Map<String, Map<Integer, MessageDeserializer<?>>> deserializersByModule;

    /**
     * 构造期从显式配置集合生成注册表。
     *
     * @param configSources 由图 / 启动壳显式提供的声明式配置类集合，SHALL NOT 为 null
     */
    /** 由图构造：构造期显式集合经 @BindsInstance 提供，委托原有只读索引构造。 */
    @Inject
    public MessageDeserializerScanner(ExplicitDeserializerConfigCollection collection) {
        this(collection.getConfigs());
    }

    public MessageDeserializerScanner(Collection<DeserializerConfigSource> configSources) {
        Objects.requireNonNull(configSources, "configSources");
        Map<Integer, MessageDeserializer<?>> global = new HashMap<>();
        Map<String, Map<Integer, MessageDeserializer<?>>> byModule = new HashMap<>();

        int declaredCount = 0;
        for (DeserializerConfigSource config : configSources) {
            com.gzc.just.play.last.war.common.annotation.MessageDeserializer[] annotations =
                config.getClass().getAnnotationsByType(
                    com.gzc.just.play.last.war.common.annotation.MessageDeserializer.class);
            for (com.gzc.just.play.last.war.common.annotation.MessageDeserializer annotation : annotations) {
                if (registerDeclarative(annotation, global, byModule)) {
                    declaredCount++;
                }
            }
        }

        this.globalDeserializers = Map.copyOf(global);
        Map<String, Map<Integer, MessageDeserializer<?>>> immutableByModule = new HashMap<>();
        for (Map.Entry<String, Map<Integer, MessageDeserializer<?>>> entry : byModule.entrySet()) {
            immutableByModule.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        this.deserializersByModule = Map.copyOf(immutableByModule);

        LOGGER.info("Message deserializer registry initialized: {} configs, {} declared, {} global, {} modules",
            configSources.size(), declaredCount, globalDeserializers.size(), deserializersByModule.size());
    }

    /**
     * 从声明式注解创建通用反序列化器并写入构造期临时索引。
     *
     * @param annotation 声明式注解
     * @param global 全局临时索引
     * @param byModule 模块临时索引
     * @return 是否成功注册
     */
    @SuppressWarnings("unchecked")
    private boolean registerDeclarative(
        com.gzc.just.play.last.war.common.annotation.MessageDeserializer annotation,
        Map<Integer, MessageDeserializer<?>> global,
        Map<String, Map<Integer, MessageDeserializer<?>>> byModule) {
        int messageId = annotation.messageId();
        Class<?> messageType = annotation.messageType();
        String module = annotation.module();
        String name = annotation.name().isEmpty() ? messageType.getSimpleName() + "Deserializer" : annotation.name();

        if (!MessageLite.class.isAssignableFrom(messageType)) {
            LOGGER.warn("Message type {} is not a Protobuf message, skipping declarative deserializer for messageId: {}",
                messageType.getName(), messageId);
            return false;
        }

        DeserializeOptions options =
            DeserializeOptions.defaults();
        if (annotation.compression()) {
            options.withCompression(annotation.compressionType());
        }
        if (annotation.encryption()) {
            options.withEncryption(annotation.encryptionType(), null);
        }

        GenericProtobufDeserializer<?> deserializer = new GenericProtobufDeserializer<>(
            (Class<? extends MessageLite>) messageType, messageId, module, options);
        registerInternal(deserializer, messageId, module, name, global, byModule);
        return true;
    }

    /**
     * 写入全局与模块两级索引，重复 msgId 保留覆盖告警。
     *
     * @param deserializer 待注册的反序列化器
     * @param messageId 消息 ID
     * @param module 模块名
     * @param name 反序列化器名称
     * @param global 全局临时索引
     * @param byModule 模块临时索引
     */
    private void registerInternal(MessageDeserializer<?> deserializer, int messageId, String module, String name,
        Map<Integer, MessageDeserializer<?>> global,
        Map<String, Map<Integer, MessageDeserializer<?>>> byModule) {
        MessageDeserializer<?> existing = global.get(messageId);
        if (existing != null) {
            LOGGER.warn("Overriding deserializer for messageId {}: {} -> {}",
                messageId, existing.getClass().getSimpleName(), name);
        }
        global.put(messageId, deserializer);

        if (!module.isEmpty()) {
            Map<Integer, MessageDeserializer<?>> table = byModule.get(module);
            if (table == null) {
                table = new HashMap<>();
                byModule.put(module, table);
            }
            MessageDeserializer<?> existingInModule = table.get(messageId);
            if (existingInModule != null) {
                LOGGER.warn("Overriding deserializer for messageId {} in module {}: {} -> {}",
                    messageId, module, existingInModule.getClass().getSimpleName(), name);
            }
            table.put(messageId, deserializer);
        }
    }

    /**
     * 按消息 ID 获取全局反序列化器。
     *
     * @param messageId 消息 ID
     * @param <T> 反序列化结果类型
     * @return 反序列化器，未注册返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> MessageDeserializer<T> getDeserializer(int messageId) {
        return (MessageDeserializer<T>) globalDeserializers.get(messageId);
    }

    /**
     * 按模块与消息 ID 获取反序列化器。
     *
     * @param messageId 消息 ID
     * @param module 模块名
     * @param <T> 反序列化结果类型
     * @return 反序列化器，未注册返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> MessageDeserializer<T> getDeserializer(int messageId, String module) {
        Map<Integer, MessageDeserializer<?>> table = deserializersByModule.get(module);
        return table == null ? null : (MessageDeserializer<T>) table.get(messageId);
    }

    /**
     * 先按模块查找，未命中回退全局索引（对齐原静态工厂的取用语义）。
     *
     * @param messageId 消息 ID
     * @param module 模块名，可为 null
     * @param <T> 反序列化结果类型
     * @return 反序列化器，未注册返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> MessageDeserializer<T> getDeserializerWithModuleFallback(int messageId, String module) {
        if (module != null) {
            Map<Integer, MessageDeserializer<?>> table = deserializersByModule.get(module);
            if (table != null) {
                MessageDeserializer<?> found = table.get(messageId);
                if (found != null) {
                    return (MessageDeserializer<T>) found;
                }
            }
        }
        return (MessageDeserializer<T>) globalDeserializers.get(messageId);
    }

    /**
     * 获取全部全局反序列化器。
     *
     * @return 全局索引的副本
     */
    public Map<Integer, MessageDeserializer<?>> getAllDeserializers() {
        return new HashMap<>(globalDeserializers);
    }

    /**
     * 获取指定模块的全部反序列化器。
     *
     * @param module 模块名
     * @return 该模块索引的副本
     */
    public Map<Integer, MessageDeserializer<?>> getDeserializersForModule(String module) {
        Map<Integer, MessageDeserializer<?>> table = deserializersByModule.get(module);
        return table == null ? new HashMap<>() : new HashMap<>(table);
    }

    /**
     * 获取所有模块的索引副本。
     *
     * @return 模块名到索引副本的映射
     */
    public Map<String, Map<Integer, MessageDeserializer<?>>> getAllDeserializersByModule() {
        Map<String, Map<Integer, MessageDeserializer<?>>> result = new HashMap<>();
        for (Map.Entry<String, Map<Integer, MessageDeserializer<?>>> entry
            : deserializersByModule.entrySet()) {
            result.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        return result;
    }
}
