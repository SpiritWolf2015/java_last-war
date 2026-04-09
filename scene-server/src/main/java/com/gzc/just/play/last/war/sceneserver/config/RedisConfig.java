package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Redis缓存配置类。
 */
@Configuration
@EnableCaching
@ConditionalOnClass(RedisConnectionFactory.class)
public class RedisConfig {

    @Value("${lastwar.cache.player-cache-ttl:300}")
    private int playerCacheTtl;

    @Value("${lastwar.cache.npc-cache-ttl:600}")
    private int npcCacheTtl;

    @Value("${lastwar.cache.config-cache-ttl:3600}")
    private int configCacheTtl;

    /**
     * Redis缓存管理器配置（默认启用）
     */
    @Bean
    @ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
    public CacheManager redisCacheManager(RedisConnectionFactory redisConnectionFactory) {
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofMinutes(10))
            .serializeKeysWith(RedisSerializationContext.SerializationPair
                .fromSerializer(new StringRedisSerializer()))
            .serializeValuesWith(RedisSerializationContext.SerializationPair
                .fromSerializer(new GenericJackson2JsonRedisSerializer()))
            .disableCachingNullValues();

        Map<String, RedisCacheConfiguration> cacheConfigurations = new HashMap<>();

        cacheConfigurations.put("player-inventory", defaultConfig.entryTtl(Duration.ofSeconds(playerCacheTtl)));
        cacheConfigurations.put("npc-configs", defaultConfig.entryTtl(Duration.ofSeconds(npcCacheTtl)));
        cacheConfigurations.put("npc-instances", defaultConfig.entryTtl(Duration.ofSeconds(npcCacheTtl)));
        cacheConfigurations.put("game-configs", defaultConfig.entryTtl(Duration.ofSeconds(configCacheTtl)));
        cacheConfigurations.put("teams", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigurations.put("team-members", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigurations.put("player-achievements", defaultConfig.entryTtl(Duration.ofMinutes(30)));
        cacheConfigurations.put("battles", defaultConfig.entryTtl(Duration.ofMinutes(30)));
        cacheConfigurations.put("battle-participants", defaultConfig.entryTtl(Duration.ofMinutes(30)));

        return RedisCacheManager.builder(redisConnectionFactory)
            .cacheDefaults(defaultConfig)
            .withInitialCacheConfigurations(cacheConfigurations)
            .build();
    }

    /**
     * 测试/本地无 Redis 场景下的兜底缓存实现：使用内存 Map。
     */
    @Bean
    @ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "false")
    public CacheManager inMemoryCacheManager() {
        return new ConcurrentMapCacheManager(
            "player-inventory",
            "npc-configs",
            "npc-instances",
            "game-configs",
            "teams",
            "team-members",
            "player-achievements",
            "battles",
            "battle-participants"
        );
    }
}
