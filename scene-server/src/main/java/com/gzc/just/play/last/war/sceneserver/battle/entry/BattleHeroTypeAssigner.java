package com.gzc.just.play.last.war.sceneserver.battle.entry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;

/**
 * 战斗内英雄差异化分配（change: battle-hero-variety）。
 * <p>
 * 背景：{@code BattleService#bootstrapBattleWorldIfNeeded} 原先对未指定英雄的座位统一兜底成 10001，
 * 导致 6 个座位模型全同（C++ SSBattle.cpp:335-342 也是回退默认英雄，本次属联调增强）。
 * <p>
 * 规则（design.md §6）：
 * <ol>
 *     <li>OB 位填 0，调用方按原逻辑 continue 跳过；</li>
 *     <li>真人 {@code characterTypeId > 0} 时沿用并占坑，绝不被随机覆盖；</li>
 *     <li>其余座位从 {@link UnitConfigManager#getRobotChooseHeroList()} 池中随机取未占用的；</li>
 *     <li>池为空 -> 全部回退 10001 并 warn；池不足 -> 先不重复取完，剩余允许重复并 warn；</li>
 * </ol>
 * 全程不因池的问题抛异常（design.md §5：宁可开不了局也不让联调阻塞）。
 */
@Component
public class BattleHeroTypeAssigner {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleHeroTypeAssigner.class);

    /** 地图默认英雄：池不可用时保持现状行为（对齐 C++ 回退默认英雄）。 */
    public static final int DEFAULT_HERO_TYPE_ID = 10001;

    /** seed 非正时回退的稳定种子：保证同一现场仍可复现，而不是退化成不可回放的随机。 */
    private static final long FALLBACK_SEED = 20240601L;

    private final UnitConfigManager unitConfigManager;

    public BattleHeroTypeAssigner(UnitConfigManager unitConfigManager) {
        this.unitConfigManager = unitConfigManager;
    }

    /**
     * 为一场战斗的所有座位分配 heroTypeId。
     *
     * @param seed  随机源，调用方传 {@code BattleSession.getRandomSeed()}；{@code <= 0} 时内部回退稳定值
     * @param users 座位列表，调用方按 bootstrap 的 sortedUsers 顺序传入
     * @return 与 users 下标一一对应的数组；OB 位（isObserver=true）填 0
     */
    public int[] assign(long seed, List<BattleUserInfo> users) {
        if (users == null || users.isEmpty()) {
            return new int[0];
        }

        List<Integer> pool = loadPool();
        Random random = new Random(seed > 0 ? seed : FALLBACK_SEED);

        int[] result = new int[users.size()];
        Set<Integer> used = new HashSet<>();
        List<Integer> available = new ArrayList<>();

        boolean poolEmpty = pool.isEmpty();
        if (poolEmpty) {
            LOGGER.warn("[BATTLE_HERO_ASSIGN] Robot hero pool is empty (NotifyHeroCfgList not received?), "
                + "fall back to default hero {} for all, seats={}", DEFAULT_HERO_TYPE_ID, users.size());
        }

        // 第一遍：真人自选优先并占坑（占坑必须先完成，否则随机会撞到玩家已选的英雄）
        for (int i = 0; i < users.size(); i++) {
            BattleUserInfo user = users.get(i);
            if (user == null) {
                result[i] = 0;
                continue;
            }
            if (user.getIsObserver()) {
                result[i] = 0;
                continue;
            }
            Integer chosen = user.getCharacterTypeId();
            if (chosen != null && chosen > 0) {
                result[i] = chosen;
                used.add(chosen);
            } else if (poolEmpty) {
                result[i] = DEFAULT_HERO_TYPE_ID;
            } else {
                result[i] = 0; // 待第二遍随机填充
            }
        }

        if (poolEmpty) {
            return result;
        }

        for (Integer heroTypeId : pool) {
            if (!used.contains(heroTypeId)) {
                available.add(heroTypeId);
            }
        }

        // 第二遍：为未指定英雄的座位随机取；先不重复取完，池不够时允许重复
        boolean duplicated = false;
        for (int i = 0; i < users.size(); i++) {
            if (result[i] != 0 || users.get(i) == null || users.get(i).getIsObserver()) {
                continue;
            }
            int picked;
            if (!available.isEmpty()) {
                picked = available.remove(random.nextInt(available.size()));
            } else {
                picked = pool.get(random.nextInt(pool.size()));
                duplicated = true;
            }
            used.add(picked);
            result[i] = picked;
        }

        if (duplicated) {
            LOGGER.warn(
                "[BATTLE_HERO_ASSIGN] Hero pool insufficient (pool={}, seats={}), some seats reuse the same hero",
                pool.size(), users.size());
        }
        return result;
    }

    private List<Integer> loadPool() {
        if (unitConfigManager == null) {
            return new ArrayList<>();
        }
        List<Integer> pool = unitConfigManager.getRobotChooseHeroList();
        return pool == null ? new ArrayList<>() : new ArrayList<>(pool);
    }
}
