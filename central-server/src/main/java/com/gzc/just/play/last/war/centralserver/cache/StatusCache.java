package com.gzc.just.play.last.war.centralserver.cache;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import java.util.Optional;

/**
 * 用户状态缓存接口
 * 支持切换底层缓存 (Caffeine vs Redis)
 */
public interface StatusCache {
    void put(User user);
    Optional<User> get(Long id);
    void evict(Long id);
    // Optional: add more methods like putIfAbsent, etc.
}
