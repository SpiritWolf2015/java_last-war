package com.gzc.just.play.last.war.common.share.cache.impl;

import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import com.gzc.just.play.last.war.common.config.ProcessConfigFactoryDao;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.share.cache.CacheType;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;

/**
 * CLUSTER 形态的 Redis 缓存实现（Jedis）。
 *
 * <p>覆盖 {@link UnifiedCacheService} 全部方法，值序列化沿用 {@link CaffeineCacheService} 的口径
 * （String 直存、其它对象转 JSON）。连接参数在构造期从 {@link ServerConfig} 快照读取，
 * JedisPool SHALL 在构造期创建连接池对象（不发起网络连接）；连接失败 SHALL 抛运行时异常，SHALL NOT 静默降级（A4）。
 */
public class RedisCacheService implements UnifiedCacheService, ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedisCacheService.class);

    private final String host;

    private final int port;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final JedisPool pool;

    /** 用默认配置构造，供可控门禁使用（构造期不触网）。 */
    public RedisCacheService(ProcessConfigFactoryDao processConfigFactoryDao) {
        this(processConfigFactoryDao.serverConfig(Collections.emptyMap()));
    }

    /**
     * 从启动配置快照构造。
     *
     * @param config 启动配置快照
     */
    public RedisCacheService(ServerConfig config) {
        ServerConfigXml xml = StartupComponent.create().serverConfigXml();
        this.host = xml.textConfig(config, "redis.host", "localhost");
        this.port = xml.intConfig(config, "redis.port", 6379);
        this.pool = new JedisPool(host, port);
        LOGGER.info("Redis cache service created, host={}, port={}", host, port);
    }

    /**
     * 查询构造期解析出的Redis 主机，供可控门禁与运维诊断使用。
     *
     * @return Redis 主机
     */
    public String getRedisHost() {
        return host;
    }

    /**
     * 查询构造期解析出的Redis 端口，供可控门禁与运维诊断使用。
     *
     * @return Redis 端口
     */
    public int getRedisPort() {
        return port;
    }

    @Override
    public <T> T get(String key, Class<T> clazz) {
        try (Jedis jedis = jedisPool().getResource()) {
            String value = jedis.get(key);
            if (value == null) {
                return null;
            }
            if (clazz == String.class) {
                return clazz.cast(value);
            }
            return objectMapper.readValue(value, clazz);
        } catch (Exception e) {
            throw new IllegalStateException("Redis get failed: key=" + key, e);
        }
    }

    @Override
    public void set(String key, Object value) {
        set(key, value, CacheImplConsts.DEFAULT_EXPIRE_SECONDS);
    }

    @Override
    public void set(String key, Object value, long timeout, TimeUnit timeUnit) {
        set(key, value, timeUnit.toSeconds(timeout));
    }

    @Override
    public void set(String key, Object value, long timeoutSeconds) {
        String serialized = serialize(value);
        try (Jedis jedis = jedisPool().getResource()) {
            if (timeoutSeconds > 0L) {
                jedis.setex(key, timeoutSeconds, serialized);
            } else {
                jedis.set(key, serialized);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Redis set failed: key=" + key, e);
        }
    }

    @Override
    public void set(String key, Object value, Duration duration) {
        set(key, value, duration.getSeconds());
    }

    @Override
    public void delete(String key) {
        try (Jedis jedis = jedisPool().getResource()) {
            jedis.del(key);
        } catch (Exception e) {
            throw new IllegalStateException("Redis delete failed: key=" + key, e);
        }
    }

    @Override
    public void delete(Collection<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        try (Jedis jedis = jedisPool().getResource()) {
            jedis.del(keys.toArray(new String[0]));
        } catch (Exception e) {
            throw new IllegalStateException("Redis batch delete failed", e);
        }
    }

    @Override
    public void deleteByPattern(String pattern) {
        try (Jedis jedis = jedisPool().getResource()) {
            Set<String> matched = jedis.keys(pattern);
            if (!matched.isEmpty()) {
                jedis.del(matched.toArray(new String[0]));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Redis delete by pattern failed: pattern=" + pattern, e);
        }
    }

    @Override
    public boolean exists(String key) {
        try (Jedis jedis = jedisPool().getResource()) {
            return jedis.exists(key);
        } catch (Exception e) {
            throw new IllegalStateException("Redis exists failed: key=" + key, e);
        }
    }

    @Override
    public <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz) {
        return getOrSet(key, supplier, clazz, CacheImplConsts.DEFAULT_EXPIRE_SECONDS);
    }

    @Override
    public <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz, long timeoutSeconds) {
        T value = get(key, clazz);
        if (value == null) {
            value = supplier.get();
            if (value != null) {
                set(key, value, timeoutSeconds);
            }
        }
        return value;
    }

    @Override
    public <T> Map<String, T> multiGet(Collection<String> keys, Class<T> clazz) {
        Map<String, T> result = new HashMap<>();
        for (String key : keys) {
            T value = get(key, clazz);
            if (value != null) {
                result.put(key, value);
            }
        }
        return result;
    }

    @Override
    public Long increment(String key) {
        return increment(key, 1L);
    }

    @Override
    public Long increment(String key, long delta) {
        try (Jedis jedis = jedisPool().getResource()) {
            return jedis.incrBy(key, delta);
        } catch (Exception e) {
            throw new IllegalStateException("Redis increment failed: key=" + key, e);
        }
    }

    @Override
    public Long decrement(String key) {
        return decrement(key, 1L);
    }

    @Override
    public Long decrement(String key, long delta) {
        try (Jedis jedis = jedisPool().getResource()) {
            return jedis.decrBy(key, delta);
        } catch (Exception e) {
            throw new IllegalStateException("Redis decrement failed: key=" + key, e);
        }
    }

    @Override
    public boolean expire(String key, long timeout, TimeUnit timeUnit) {
        try (Jedis jedis = jedisPool().getResource()) {
            Long applied = jedis.expire(key, timeUnit.toSeconds(timeout));
            return applied != null && applied > 0L;
        } catch (Exception e) {
            throw new IllegalStateException("Redis expire failed: key=" + key, e);
        }
    }

    @Override
    public Long getExpire(String key, TimeUnit timeUnit) {
        try (Jedis jedis = jedisPool().getResource()) {
            Long ttl = jedis.ttl(key);
            if (ttl == null || ttl < 0L) {
                return null;
            }
            return timeUnit.convert(ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("Redis getExpire failed: key=" + key, e);
        }
    }

    @Override
    public Set<String> keys(String pattern) {
        try (Jedis jedis = jedisPool().getResource()) {
            Set<String> matched = jedis.keys(pattern);
            return matched == null ? new HashSet<>() : matched;
        } catch (Exception e) {
            throw new IllegalStateException("Redis keys failed: pattern=" + pattern, e);
        }
    }

    @Override
    public void clear() {
        try (Jedis jedis = jedisPool().getResource()) {
            jedis.flushDB();
        } catch (Exception e) {
            throw new IllegalStateException("Redis clear failed", e);
        }
    }

    @Override
    public Object getStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("type", CacheType.REDIS.getName());
        stats.put("host", host);
        stats.put("port", port);
        return stats;
    }

    @Override
    public CacheType getCacheType() {
        return CacheType.REDIS;
    }

    /** 取构造期创建的连接池对象。 */
    private JedisPool jedisPool() {
        return pool;
    }

    /** 把值序列化为 Redis 字符串，口径与 CaffeineCacheService 一致。 */
    private String serialize(Object value) {
        if (value instanceof String) {
            return (String) value;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Redis serialize failed", e);
        }
    }
}
