package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 阶段 C 4.1c' 方案 A 源码锁：3 消费端声明按能力域收窄与 typed getter 层。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。A-1 收窄 12 处单能力域声明；
 * A-2 把 4 处跨能力域声明拆成两个窄接口变量、在 {@code 四层职责类} 建 11 个
 * typed getter、并把 3 个 {@code getXxxAccess} fallback 的局部变量类型收窄。
 * {@code RobotBtUtil.sessionOf} 单一入口按 D30 留 A-3，由对称断言锁定。
 */
@DisplayName("4.1c' A-1/A-2 消费端按能力域收窄")
class ConsumerSiteNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String COMBAT = MAIN + "process/BattleUnitCombatService.java";

    private static final String MOVEMENT = MAIN + "process/BattleUnitMovementService.java";

    private static final String GAME_UNIT = MAIN + "gameobject/unit/GameUnit.java";

    private static final String GAME_UNIT_UTILS = MAIN + "battle/system/GameUnitQueryService.java";

    private static final String ASSEMBLER = MAIN + "battle/di/BattleGraphInitializer.java";

    private static final String ROBOT_BT_UTIL = MAIN + "ai/robot/RobotBtUtil.java";

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitCombatService 全部声明按能力域收窄，零聚合契约")
    void runtimeObjectNarrowed_combatSitesUseNarrowInterfaces() throws IOException {
        String source = read(COMBAT);
        assertFalse(source.contains("BattleCapabilityBundle"), "COMBAT SHALL 零聚合契约残留");
        assertEquals(1, count(source, "BattleNotifyGateway s = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "notifyBlastHurt 归属 BattleNotifyGateway");
        assertEquals(1, count(source, "BattleEffectChainAccess session = attacker != null"),
            "getPassiveSkillManager 归属 BattleEffectChainAccess");
        assertEquals(1, count(source,
            "BattleUnitSpaceLookup session = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "resetPos 归属 BattleUnitSpaceLookup");
        assertEquals(1, count(source, "BattleUnitLookup lookup = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "getSkillManager 归属 BattleUnitLookup");
        assertEquals(1, count(source,
            "BattleIdentityAccess identity = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "getCurrentBattleTimeMillis 归属 BattleIdentityAccess");
        assertTrue(source.contains("if (lookup == null || identity == null)"),
            "两个能力域 SHALL 分别判空，语义与原单次 session 判空等价");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitMovementService 全部声明按能力域收窄，零聚合契约")
    void runtimeObjectNarrowed_movementSitesUseNarrowInterfaces() throws IOException {
        String source = read(MOVEMENT);
        assertFalse(source.contains("BattleCapabilityBundle"), "MOVE SHALL 零聚合契约残留");
        assertEquals(3,
            count(source, "BattleUnitSpaceLookup session = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "resetPos / resetPosByPath / 透传给 BattleUnitLookup 私有方法共 3 处");
        assertEquals(1, count(source, "BattleNotifyGateway session = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "notifySkillModelStartForceMoveStop 归属 BattleNotifyGateway");
        assertEquals(1, count(source, "BattleUnitLookup session = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "仅透传给私有方法的局部变量 SHALL 收窄为 BattleUnitLookup");
        assertEquals(5, count(source, "BattleUnitLookup session"),
            "1 处局部变量 + 4 处私有方法参数 SHALL 全部声明为 BattleUnitLookup");
        assertEquals(3, count(source, "BattleUnitLookup lookup = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "3 处跨能力域声明 SHALL 拆出 BattleUnitLookup 变量");
        assertEquals(3, count(source,
            "BattleEffectChainAccess effectChain = ProcessGameUnitQueryDao.getBattleSession(unit);"),
            "3 处跨能力域声明 SHALL 拆出 BattleEffectChainAccess 变量");
        assertEquals(3, count(source, "boolean checkDynamic = lookup != null;"),
            "预检开关 SHALL 由 lookup 判空，语义与原 session 判空等价");
        assertEquals(3, count(source, "effectChain != null ? effectChain.getPassiveSkillManager() : null"),
            "被动触发 SHALL 由 effectChain 判空");
        assertTrue(source.contains("BattleUnitLookup session, boolean checkStatic,"));
        assertTrue(source.contains("BattleUnitLookup session) {"));
        assertTrue(source.contains("BattleUnitLookup session, long nowMillis)"));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：A-3 拆除 sessionOf 单一入口，全库零 getSession 调用")
    void runtimeObjectNarrowed_robotEntryRemovedAndNoGetSessionCalls() throws IOException {
        String util = read(ROBOT_BT_UTIL);
        assertFalse(util.contains("sessionOf("), "RobotBtUtil.sessionOf SHALL 删除");
        assertFalse(util.contains("BattleCapabilityBundle"), "RobotBtUtil SHALL 零聚合契约残留");

        List<File> javaFiles = new ArrayList<>();
        collectJava(repoRoot().resolve(MAIN).toFile(), javaFiles);
        List<String> offenders = new ArrayList<>();
        for (File file : javaFiles) {
            String source = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (source.contains("gameUnitQueryService.getSession(") || source.contains("sessionOf(")) {
                offenders.add(file.getName());
            }
        }
        assertTrue(offenders.isEmpty(),
            "A-3 SHALL 消除全部 147 处 getSession / sessionOf 调用：" + offenders);
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：四层职责类 建立 11 个 typed getter")
    void runtimeObjectNarrowed_typedGetterLayerCoversElevenCapabilities() throws IOException {
        String source = read(GAME_UNIT_UTILS);
        String[] signatures = new String[]{
            "public BattleUnitLookup getUnitLookup(GameUnit unit)",
            "public static BattleUnitSpaceLookup getUnitSpace(GameUnit unit)",
            "public static BattleMessageGateway getMessageGateway(GameUnit unit)",
            "public static BattlePlayerIntentLookup getPlayerIntent(GameUnit unit)",
            "public static BattleIdentityAccess getIdentity(GameUnit unit)",
            "public BattleConfigLookup getConfigLookup(GameUnit unit)",
            "public static BattleRobotSkillMemoryAccess getRobotSkillMemory(GameUnit unit)",
            "public static BattleEffectChainAccess getEffectChain(GameUnit unit)",
            "public static BattleNotifyGateway getNotifyGateway(GameUnit unit)",
        };
        for (String signature : signatures) {
            assertTrue(source.contains(signature), "typed getter SHALL 存在：" + signature);
        }
        assertEquals(0, count(source, "return direct != null ? direct : unit.getBattleSession();"),
            "Scenario L3 typed getter SHALL NOT 再读能力域字段");
        assertEquals(0, count(source, "return unit.getBattleSession();"),
            "A-4 SHALL 删除 getSession，不再有裸返回聚合契约的入口");
        assertFalse(source.contains("getSession(GameUnit unit)"),
            "A-4 SHALL 删除 getSession，typed getter 层成为唯一入口");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：3 个 getXxxAccess 改实例委托，零手写 new 兜底")
    void runtimeObjectNarrowed_threeFallbacksUseNarrowLocalVariables() throws IOException {
        String source = read(GAME_UNIT_UTILS);
        assertEquals(1, count(source, "return accessFallback.getMovementAccess(unit);"));
        assertEquals(1, count(source, "return accessFallback.getBehaviorAccess(unit);"));
        assertEquals(1, count(source, "return accessFallback.getCombatAccess(unit);"));
        assertEquals(0, count(source, "new BattleUnitMovementService("));
        assertEquals(0, count(source, "new BattleUnitBehaviorService("));
        assertEquals(0, count(source, "new BattleUnitCombatService("));
        assertFalse(source.contains("BattleCapabilityBundle"),
            "四层职责类 SHALL 零聚合契约引用");
        assertEquals(0, count(source, "session = unit.getBattleSession();"),
            "Scenario L3 3 个 getXxxAccess SHALL 直接委托本场回退服务");
        String routing = read(MAIN + "process/BattleUnitAccessRouting.java");
        assertEquals(1, count(routing,
            "BattleMovementAccess session = unit == null ? null : unit.getBattleSession();"));
        assertEquals(1, count(routing,
            "BattleUnitBehaviorAccess session = unit == null ? null : unit.getBattleSession();"));
        assertEquals(1, count(routing,
            "BattleCombatAccess session = unit == null ? null : unit.getBattleSession();"));
        assertEquals(0, count(routing, "new BattleUnit"),
            "同族静态路由 SHALL NOT 在运行期手工 new 三层契约类");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：聚合契约 IS-A 各窄接口，向上转型合法")
    void runtimeObjectNarrowed_narrowInterfacesAreAssignableFromAggregate() {
        assertTrue(BattleNotifyGateway.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleEffectChainAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleUnitSpaceLookup.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleUnitSpaceLookup.class),
            "BattleUnitSpaceLookup extends BattleUnitLookup，单变量可覆盖 resetPosByPath 与 getAllUnits");
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleCapabilityBundle.class),
            "间接父契约经 BattleUnitSpaceLookup 进入聚合契约");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：本批只动消费端与 getter 层，上游单位链与装配入口未改")
    void runtimeObjectNarrowed_upstreamChainRemainsUnchanged() throws IOException {
        assertTrue(read(GAME_UNIT).contains("private final BattleCapabilityBundle battleSession;"),
            "v3：GameUnit 单字段句柄 SHALL 保持 BattleCapabilityBundle 类型");
        assertFalse(read(GAME_UNIT).contains("BattleContextView"),
            "GameUnit SHALL 零冗余聚合契约声明");
        assertTrue(read(ASSEMBLER).contains("this.unitFactory = graphBattleUnitFactory;"),
            "v3：初始化阶段 SHALL 持有图构造的单位工厂");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：收窄目标的方法归属与声明的窄接口一致")
    void runtimeObjectNarrowed_methodOwnershipMatchesDeclaredNarrowInterfaces() {
        assertTrue(hasMethod(BattleNotifyGateway.class, "notifyBlastHurt"));
        assertTrue(hasMethod(BattleNotifyGateway.class, "notifySkillModelStartForceMoveStop"));
        assertTrue(hasMethod(BattleEffectChainAccess.class, "getPassiveSkillManager"));
        assertTrue(hasMethod(BattleUnitSpaceLookup.class, "resetPos"));
        assertTrue(hasMethod(BattleUnitSpaceLookup.class, "resetPosByPath"));
        assertTrue(hasMethod(BattleUnitLookup.class, "getAllUnits"));
        assertTrue(hasMethod(BattleIdentityAccess.class, "getCurrentBattleTimeMillis"));
    }

    private static void collectJava(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                collectJava(file, out);
            } else if (file.getName().endsWith(".java")) {
                out.add(file);
            }
        }
    }

    private static boolean hasMethod(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while (true) {
            int index = source.indexOf(token, from);
            if (index < 0) {
                return total;
            }
            total++;
            from = index + token.length();
        }
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
