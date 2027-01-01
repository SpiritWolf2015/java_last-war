package com.gzc.just.play.last.war.sceneserver.battle.entry;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UserHeroConfigManager;

@DisplayName("BattleHeroTypeAssigner：战斗内英雄差异化分配")
class BattleHeroTypeAssignerTest {

    private static final long FIXED_SEED = 20261026L;

    @BeforeAll
    static void forceLog4j2Init() {
        // 首次日志事件才会触发 Log4j2 初始化/重配置，提前触发，避免后面挂上去的捕获 appender 被重配清掉
        LoggerFactory.getLogger(BattleHeroTypeAssigner.class).info("log4j2 init probe");
    }

    /** 测试用替身：只改英雄池口径，其余沿用真实 UnitConfigManager（禁止静态 getInstance 调用）。 */
    private static final class StubUnitConfigManager extends UnitConfigManager {

        private final List<Integer> pool;

        private StubUnitConfigManager(List<Integer> pool) {
            this.pool = pool;
        }

        @Override
        public List<Integer> getRobotChooseHeroList() {
            return pool;
        }
    }

    private static List<Integer> poolOf(int size) {
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            pool.add(10001 + i);
        }
        return pool;
    }

    private static List<BattleUserInfo> seats(int count) {
        List<BattleUserInfo> users = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            BattleUserInfo user = new BattleUserInfo(1000 + i, 0, "user" + i);
            BattleUserInfoServices.SERVICE.setIsObserver(user, false);
            user.setCharacterTypeId(null);
            users.add(user);
        }
        return users;
    }

    private static Set<Integer> distinctOf(int[] values) {
        Set<Integer> set = new HashSet<>();
        for (int v : values) {
            set.add(v);
        }
        return set;
    }

    /** Log4j2 日志捕获：断言降级路径确实打了 warn（本工程统一 Log4j2，非 Logback）。 */
    private static final class WarnCapture extends AbstractAppender {

        private final List<LogEvent> events = new ArrayList<>();

        private WarnCapture() {
            super("WarnCapture", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            events.add(event.toImmutable());
        }

        private boolean hasWarn() {
            return events.stream().anyMatch(e -> e.getLevel() == Level.WARN);
        }
    }

    private static Logger targetLogger() {
        return (Logger) LogManager.getLogger(BattleHeroTypeAssigner.class);
    }

    private static WarnCapture attachWarnCapture() {
        WarnCapture appender = new WarnCapture();
        appender.start();
        // 测试无 log4j2.xml：默认 root=ERROR，不显式放低该 logger 级别就拿不到 WARN 事件
        Configurator.setLevel(BattleHeroTypeAssigner.class.getName(), Level.WARN);
        targetLogger().addAppender(appender);
        return appender;
    }

    private static void detachWarnCapture(WarnCapture appender) {
        targetLogger().removeAppender(appender);
        Configurator.setLevel(BattleHeroTypeAssigner.class.getName(), Level.ERROR);
        appender.stop();
    }

    @Test
    @DisplayName("固定 seed：6 个座位分配出的 heroTypeId 两两不同")
    void assign_fixedSeed_sixSeatsAllDistinct() {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(poolOf(22)), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);

        int[] result = assigner.assign(FIXED_SEED, seats(6));

        assertEquals(6, result.length);
        for (int heroTypeId : result) {
            assertTrue(heroTypeId >= 10001 && heroTypeId <= 15000,
                "分配的英雄应落在机器人可选池 eOT 区间，实际=" + heroTypeId);
        }
        assertEquals(6, distinctOf(result).size(),
            "固定 seed 下 6 个座位应互不相同，实际=" + Arrays.toString(result));
    }

    @Test
    @DisplayName("真人自选优先：characterTypeId=12345 被保留，且随机座位不复用它")
    void assign_playerChosenHeroIsKeptAndNotReused() {
        List<Integer> pool = poolOf(22);
        pool.add(Integer.valueOf(12345));
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(pool), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);

        List<BattleUserInfo> users = seats(6);
        users.get(0).setCharacterTypeId(12345);

        int[] result = assigner.assign(FIXED_SEED, users);

        assertEquals(12345, result[0], "真人自选英雄必须被保留");
        for (int i = 1; i < result.length; i++) {
            assertTrue(result[i] != 12345, "随机座位不应复用真人已占坑的英雄，seat=" + i);
        }
        assertEquals(6, distinctOf(result).size(),
            "真人占坑后其余座位仍应互不相同，实际=" + Arrays.toString(result));
    }

    @Test
    @DisplayName("同一 seed 两次分配结果一致（可复现）")
    void assign_sameSeedTwice_resultIsStable() {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(poolOf(22)), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);
        List<BattleUserInfo> users = seats(6);

        int[] first = assigner.assign(FIXED_SEED, users);
        int[] second = assigner.assign(FIXED_SEED, users);

        assertArrayEquals(first, second);
    }

    @Test
    @DisplayName("池为空：全部回退 10001、不抛异常且有 warn")
    void assign_emptyPool_fallbackToDefaultWithWarn() {
        BattleHeroTypeAssigner assigner =
            new BattleHeroTypeAssigner(new StubUnitConfigManager(Collections.emptyList()), new UserHeroConfigManager(),
                BattleUserInfoServices.SERVICE);
        WarnCapture appender = attachWarnCapture();
        try {
            int[] result = assertDoesNotThrow(() -> assigner.assign(FIXED_SEED, seats(6)));

            assertEquals(6, result.length);
            for (int heroTypeId : result) {
                assertEquals(BattleEntryConsts.DEFAULT_HERO_TYPE_ID, heroTypeId);
            }
            assertTrue(appender.hasWarn(), "池为空时应 warn，便于联调定位 NotifyHeroCfgList 未到达");
        } finally {
            detachWarnCapture(appender);
        }
    }

    @Test
    @DisplayName("池不足 6 个：先不重复取完，剩余允许重复，不抛异常且有 warn")
    void assign_shortPool_degradeWithDuplicatesAndWarn() {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(poolOf(3)), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);
        WarnCapture appender = attachWarnCapture();
        try {
            int[] result = assertDoesNotThrow(() -> assigner.assign(FIXED_SEED, seats(6)));

            assertEquals(6, result.length);
            for (int heroTypeId : result) {
                assertTrue(heroTypeId >= 10001 && heroTypeId <= 10003,
                    "降级时也应只取池内英雄，实际=" + heroTypeId);
            }
            assertEquals(3, distinctOf(result).size(),
                "池只有 3 个时应先把 3 个不重复取完，实际=" + Arrays.toString(result));
            assertTrue(appender.hasWarn(), "池不足时应 warn");
        } finally {
            detachWarnCapture(appender);
        }
    }

    @Test
    @DisplayName("OB 位填 0，调用方按原逻辑 continue 跳过")
    void assign_observerSeat_filledWithZero() {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(poolOf(22)), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);

        List<BattleUserInfo> users = seats(3);
        BattleUserInfoServices.SERVICE.setIsObserver(users.get(1), true);

        int[] result = assigner.assign(FIXED_SEED, users);

        assertEquals(0, result[1]);
        assertTrue(result[0] > 0 && result[2] > 0);
    }

    @Test
    @DisplayName("seed<=0：回退稳定种子，不抛异常且结果可复现")
    void assign_nonPositiveSeed_fallsBackToStableSeed() {
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(
            new StubUnitConfigManager(poolOf(22)), new UserHeroConfigManager(), BattleUserInfoServices.SERVICE);
        List<BattleUserInfo> users = seats(6);

        int[] first = assertDoesNotThrow(() -> assigner.assign(0L, users));
        int[] second = assertDoesNotThrow(() -> assigner.assign(-1L, users));

        assertArrayEquals(first, second, "非正 seed 也应回退成稳定值，保证现场可复现");
        assertEquals(6, distinctOf(first).size(), "非正 seed 下同样应 6 个互不相同");
    }
}
