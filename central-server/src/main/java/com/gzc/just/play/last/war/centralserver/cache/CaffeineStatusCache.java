package com.gzc.just.play.last.war.centralserver.cache;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.user.model.User;

@Component
@Profile({"all-in-one", "dev-all-in-one"})
public class CaffeineStatusCache implements StatusCache {

    private final Cache<Long, User> cache;

    public CaffeineStatusCache() {
        this.cache = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(1, TimeUnit.HOURS)
                .build();
    }

    @Override
    public void put(User user) {
        if (user != null && user.getUserId() != null) {
            cache.put(user.getUserId(), user);
        }
    }

    @Override
    public Optional<User> get(Long id) {
        return Optional.ofNullable(cache.getIfPresent(id));
    }

    @Override
    public void evict(Long id) {
        cache.invalidate(id);
    }
}
