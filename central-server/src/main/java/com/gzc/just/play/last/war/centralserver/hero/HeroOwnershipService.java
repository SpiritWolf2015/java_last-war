package com.gzc.just.play.last.war.centralserver.hero;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;

/**
 * 玩家可选英雄的计算（移植 C++ CCSUser::GetHeroVec，CSUser.cpp:1102-1117）。
 *
 * 组成：
 * 1. 玩家已拥有的英雄（DB gameuser_hero，剔除已过期条目）；
 * 2. HeroBuyCfg 中消耗类型为免费的英雄；
 * 3. 兜底：当上述为空时（例如 dev 环境尚未灌数据），使用配置项
 *    central.hero.fallback-hero-ids，缺省取 HeroCfg 的全量英雄 id。
 */
@Service
public class HeroOwnershipService {

    private static final Logger LOGGER = LoggerFactory.getLogger(HeroOwnershipService.class);

    private final UserHeroRepository userHeroRepository;
    private final CsUserCfgManager userCfgManager;
    private final CsCfgManager csCfgManager;
    private final List<Integer> fallbackHeroIds;

    public HeroOwnershipService(UserHeroRepository userHeroRepository,
                                CsUserCfgManager userCfgManager,
                                CsCfgManager csCfgManager,
                                @Value("${central.hero.fallback-hero-ids:}") String fallbackHeroIds) {
        this.userHeroRepository = userHeroRepository;
        this.userCfgManager = userCfgManager;
        this.csCfgManager = csCfgManager;
        this.fallbackHeroIds = parseIds(fallbackHeroIds);
    }

    /** 玩家可选英雄 id（已去重，顺序稳定） */
    public List<Integer> ownedHeroIds(long userId) {
        Set<Integer> ids = new LinkedHashSet<>();

        long nowSeconds = System.currentTimeMillis() / 1000;
        List<UserHero> owned = userHeroRepository != null
                ? userHeroRepository.findByUserId(userId) : List.of();
        for (UserHero hero : owned) {
            if (hero == null || hero.getHeroId() == null || hero.getHeroId() <= 0) {
                continue;
            }
            Long endTime = hero.getHeroEndTime();
            boolean permanent = endTime == null || endTime == UserHero.PERSIST_TIME_ALWAYS;
            if (!permanent && endTime <= nowSeconds) {
                continue;
            }
            ids.add(hero.getHeroId());
        }

        if (userCfgManager != null) {
            ids.addAll(userCfgManager.freeHeroIds());
        }

        if (ids.isEmpty()) {
            List<Integer> fallback = !this.fallbackHeroIds.isEmpty()
                    ? this.fallbackHeroIds
                    : new ArrayList<>(csCfgManager.getHeroCfgMap().keySet());
            if (!fallback.isEmpty()) {
                LOGGER.warn("[HeroOwnership] user {} has no hero data, use fallback hero ids: {}",
                        userId, fallback);
                ids.addAll(fallback);
            }
        }
        return new ArrayList<>(ids);
    }

    private static List<Integer> parseIds(String text) {
        List<Integer> ids = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return ids;
        }
        for (String part : text.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                ids.add(Integer.parseInt(trimmed));
            } catch (NumberFormatException e) {
                LOGGER.warn("[HeroOwnership] ignore invalid hero id in fallback config: {}", trimmed);
            }
        }
        return ids;
    }
}
