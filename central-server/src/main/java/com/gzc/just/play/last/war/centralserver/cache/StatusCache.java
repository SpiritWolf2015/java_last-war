package com.gzc.just.play.last.war.centralserver.cache;

import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.user.model.User;

/**
 * 用户状态缓存接口
 * 支持切换底层缓存 (Caffeine vs Redis)
 */
public interface StatusCache {
    void put(User user);

    Optional<User> get(Long id);

    void evict(Long id);
    // 可选：后续可补充 putIfAbsent 等方法
}
