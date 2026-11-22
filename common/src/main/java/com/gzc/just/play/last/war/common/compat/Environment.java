package com.gzc.just.play.last.war.common.compat;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 运行环境视图（无 Spring 依赖的自有等价类型）。
 *
 * <p>属性读取顺序：系统属性优先，其次环境变量；激活形态取自系统属性
 * {@code deployment.mode} 或 {@code spring.profiles.active} 的兼容键，缺省为
 * {@code dev-all-in-one}。
 */
public class Environment {

    /** @return 当前激活的形态名称数组 */
    public String[] getActiveProfiles() {
        String mode = System.getProperty("deployment.mode",
            System.getProperty("spring.profiles.active", "dev-all-in-one"));
        Set<String> profiles = new LinkedHashSet<>(Arrays.asList(mode.split(",")));
        return profiles.toArray(new String[0]);
    }

    /**
     * 判断是否接受给定形态。
     *
     * @param profiles 形态表达式（本实现按精确名称匹配）
     * @return 是否匹配
     */
    public boolean acceptsProfiles(String... profiles) {
        Set<String> active = new LinkedHashSet<>(Arrays.asList(getActiveProfiles()));
        for (String candidate : profiles) {
            if (active.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 读取字符串属性。
     *
     * @param key 属性键
     * @return 属性值，未配置返回 null
     */
    public String getProperty(String key) {
        return System.getProperty(key, System.getenv(key));
    }

    /**
     * 读取带默认值的字符串属性。
     *
     * @param key 属性键
     * @param defaultValue 默认值
     * @return 属性值
     */
    public String getProperty(String key, String defaultValue) {
        String value = getProperty(key);
        return value == null ? defaultValue : value;
    }

    /**
     * 读取带类型转换与默认值的属性。
     *
     * @param key 属性键
     * @param requiredType 期望类型
     * @param defaultValue 默认值
     * @param <T> 结果类型
     * @return 属性值
     */
    public <T> T getProperty(String key, Class<T> requiredType, T defaultValue) {
        String text = getProperty(key);
        if (text == null) {
            return defaultValue;
        }
        if (requiredType == Boolean.class) {
            return requiredType.cast(Boolean.parseBoolean(text));
        }
        if (requiredType == Integer.class) {
            return requiredType.cast(Integer.parseInt(text));
        }
        if (requiredType == Long.class) {
            return requiredType.cast(Long.parseLong(text));
        }
        return requiredType.cast(text);
    }

    /**
     * 判断属性是否存在。
     *
     * @param key 属性键
     * @return 是否存在
     */
    public boolean containsProperty(String key) {
        return getProperty(key) != null;
    }
}
