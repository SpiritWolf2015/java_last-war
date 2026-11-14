package com.gzc.just.play.last.war.common.di;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;

/**
 * 消息处理器与反序列化配置的唯一显式装配点。
 *
 * <p>8.2b-2a：把原先散在 {@code MessageHandlerRegistry} / {@code MessageDeserializerScanner} /
 * {@code MessageHandlerScanner} 类上的 {@code @Component} 按类型收集，收敛到这一处构造期装配。
 * 集合以不可变值对象封装，来源只有本配置类的两个 {@code @Bean} 参数；后续子批 SHALL 只替换
 * 这两处的元素来源为各模块 {@code RootComponent} 的 {@code @IntoSet} 集合，
 * SHALL NOT 再改动 registry / scanner / 框架注入链路。
 *
 * <p>8.2d-2 清业务类 {@code @Component} 时，SHALL 只在这两处显式列出处理器 / 配置，
 * 不依赖容器按类型扫描。all-in-one 与各模块启动壳共用本配置（common 包只注册一次），
 * SHALL NOT 出现第二装配点。
 */
@Configuration
public class ExplicitCollectionConfig {

    /**
     * 构造显式处理器集合：聚合各模块图入口的 contribution，SHALL NOT 回退到容器按类型扫描。
     *
     * <p>8.2b-2b-3 起 7 个模块全部接入 contribution，故去掉 {@code springHandlers} 回退参数；
     * 8.2d-2 清业务类 {@code @Component} 后集合仍由图入口提供，注册链不断。
     *
     * @param contributions 各模块图入口贡献的图集合
     * @return 不可变处理器集合
     */
    @Bean
    public ExplicitHandlerCollection explicitHandlerCollection(
        List<HandlerCollectionContribution> contributions) {
        Set<SimpleMessageHandler> merged = new HashSet<>();
        for (HandlerCollectionContribution contribution : contributions) {
            merged.addAll(contribution.handlers());
        }
        return new ExplicitHandlerCollection(merged);
    }

    /**
     * 构造显式反序列化配置集合：聚合各 contribution，SHALL NOT 直接按类型扫描容器。
     *
     * <p>8.2d-2-4 起与处理器集合对称，由 {@link DeserializerConfigContribution} 提供；
     * 后续清 {@code *DeserializerConfig} 的 {@code @Component} 时 SHALL 只替换 contribution
     * 的元素来源，SHALL NOT 改动 scanner / 框架注入链路。
     *
     * @param contributions 各启动壳 / 图入口贡献的配置集合
     * @return 不可变配置集合
     */
    @Bean
    public ExplicitDeserializerConfigCollection explicitDeserializerConfigCollection(
        List<DeserializerConfigContribution> contributions) {
        Set<DeserializerConfigSource> merged = new HashSet<>();
        for (DeserializerConfigContribution contribution : contributions) {
            merged.addAll(contribution.configs());
        }
        return new ExplicitDeserializerConfigCollection(merged);
    }

    /**
     * 由显式集合构造处理器注册表。
     *
     * @param collection 显式处理器集合
     * @return 处理器注册表
     */
    @Bean
    public MessageHandlerRegistry messageHandlerRegistry(ExplicitHandlerCollection collection) {
        return new MessageHandlerRegistry(collection.handlers());
    }

    /**
     * 由显式集合构造反序列化注册表。
     *
     * @param collection 显式配置集合
     * @return 反序列化注册表
     */
    @Bean
    public MessageDeserializerScanner messageDeserializerScanner(
        ExplicitDeserializerConfigCollection collection) {
        return new MessageDeserializerScanner(collection.configs());
    }

    /**
     * 由注册表构造处理器注册入口。
     *
     * @param registry 处理器注册表
     * @return 处理器注册入口
     */
    @Bean
    public MessageHandlerScanner messageHandlerScanner(MessageHandlerRegistry registry) {
        return new MessageHandlerScanner(registry);
    }
}
