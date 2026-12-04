package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C 4.0 批 3 验收：剩余能力门面只做单行委托、无运行态字段、不入编译期图。
 *
 * <p>对应 spec scenario「聚合契约退化为纯委托门面」。门面本身不是 BattleContextView 的实现者
 * （唯一聚合实现者仍是 BattleSession），本测试锁定其委托纯粹性与装配期接线，
 * 防止后续批次在门面里回添业务逻辑、运行态或把门面塞进编译期 Dagger 图。
 */
@DisplayName("剩余能力门面委托纯粹性")
class BattleResidualFacadeDelegationOnlyTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String FACADE = MAIN + "battle/world/BattleResidualCapabilityFacade.java";
    private static final String ASSEMBLER = MAIN + "battle/di/BattleAssembler.java";
    private static final String COMPONENT = MAIN + "battle/di/BattleComponent.java";
    private static final String MODULE = MAIN + "battle/di/BattleContextModule.java";

    private static final Pattern DELEGATION =
        Pattern.compile("(return )?session\\.[A-Za-z0-9_]+\\(.*\\);");

    @Test
    @DisplayName("contextViewDelegationOnly：门面仅持有不可变聚合契约视图字段")
    void contextViewDelegationOnly_facadeHoldsOnlyImmutableContractView() {
        Field[] fields = BattleResidualCapabilityFacade.class.getDeclaredFields();
        assertEquals(1, fields.length, "门面 SHALL 只声明 1 个委托目标字段");
        Field field = fields[0];
        assertEquals("session", field.getName());
        assertEquals(BattleContextView.class, field.getType(),
            "字段静态类型 SHALL 是聚合契约而非具体根类（过 BattleLayerContractTest）");
        assertTrue(Modifier.isPrivate(field.getModifiers()) && Modifier.isFinal(field.getModifiers()),
            "委托目标 SHALL 不可变、不承载运行态");
        assertFalse(field.getType() == BattleSession.class,
            "对称断言：SHALL NOT 回退为 BattleSession 具体类型");
    }

    @Test
    @DisplayName("contextViewDelegationOnly：99 个方法体全部单行委托")
    void contextViewDelegationOnly_ninetyNineMethodsArePureDelegation() throws IOException {
        String source = read(FACADE);
        int declared = 0;
        for (Method method : BattleResidualCapabilityFacade.class.getDeclaredMethods()) {
            if (!method.isBridge()) {
                declared++;
            }
        }
        assertEquals(99, declared, "门面 SHALL 恰好实现 99 个接口方法");
        assertEquals(99, count(source, "@Override"));
        assertEquals(99, count(source, "session."));
        assertEquals(38, count(source, "return session."),
            "38 个有返回值的方法 SHALL 以 return 委托");
        String[] parts = source.split("@Override");
        assertEquals(100, parts.length, "1 个类头 + 99 个方法");
        for (int i = 1; i < parts.length; i++) {
            String body = parts[i];
            int open = body.indexOf('{');
            int close = body.indexOf('}');
            String statement = body.substring(open + 1, close).replaceAll("\\s+", " ").trim();
            assertTrue(DELEGATION.matcher(statement).matches(),
                "第 " + i + " 个方法体 SHALL 仅含单行委托: " + statement);
        }
    }

    @Test
    @DisplayName("contextViewDelegationOnly：门面不含线程门禁 / 热更敏感形态 / 业务逻辑")
    void contextViewDelegationOnly_noGateOrHotswapOrBusinessShapes() throws IOException {
        String source = read(FACADE);
        for (String forbidden : new String[] {"gateHelper", "shouldEnqueueToBattleThread",
            "submitCommand(", "->", "switch", "static ", "new ", "synchronized", "volatile",
            "if (", "for (", "while (", "try {", "throw "}) {
            assertFalse(source.contains(forbidden), "门面 SHALL NOT 出现 " + forbidden);
        }
        assertEquals(1, count(source, "implements "));
        assertEquals(1, count(source, "class "), "一文件一主体");
    }

    @Test
    @DisplayName("contextViewDelegationOnly：门面不是聚合契约实现者，不反向依赖根对象类型")
    void contextViewDelegationOnly_facadeIsNotAggregateImplementor() {
        Class<?> facade = BattleResidualCapabilityFacade.class;
        assertFalse(BattleContextView.class.isAssignableFrom(facade),
            "门面 SHALL NOT implements BattleContextView（避免第二个聚合实现者）");
        assertFalse(BattleSession.class.isAssignableFrom(facade));
        assertEquals(8, facade.getInterfaces().length, "7 个窄接口 + InBattleController");
        assertTrue(BattleContextView.class.isAssignableFrom(BattleSession.class),
            "对称断言：唯一聚合实现者仍是 BattleSession");
    }

    @Test
    @DisplayName("contextViewDelegationOnly：门面不入编译期 Dagger 图且早于 service 创建")
    void contextViewDelegationOnly_facadeStaysOutOfCompileTimeGraph() throws IOException {
        assertFalse(read(COMPONENT).contains("BattleResidualCapabilityFacade"),
            "BattleComponent SHALL NOT 暴露门面");
        assertFalse(read(MODULE).contains("BattleResidualCapabilityFacade"),
            "BattleContextModule SHALL NOT 绑定门面");
        String assembler = read(ASSEMBLER);
        int created = assembler.indexOf("residualFacade = new BattleResidualCapabilityFacade(session);");
        int firstService = assembler.indexOf("lookupGateway = new BattleLookupGatewayImpl(");
        assertTrue(created >= 0 && firstService > created,
            "门面 SHALL 由装配器在全部 service 之前构造");
    }

    @Test
    @DisplayName("contextViewDelegationOnly：装配器接线形态锁定，防 session 回退")
    void contextViewDelegationOnly_assemblerWiringIsLocked() throws IOException {
        String assembler = read(ASSEMBLER);
        assertEquals(39, count(assembler, "residualFacade"),
            "37 处实参（B3 快照 + 新 change BattleHeroAssistService 各新增 1 处 outboundGateway）+ 字段声明 1 + 创建 1");
        assertEquals(3, count(assembler, "BattleResidualCapabilityFacade"),
            "import 1 + 字段类型 1 + new 1");
        assertEquals(18, countWord(assembler, "session"),
            "18 = D25 的 17 处 + B3 BattleReconnectSnapshotService 创建时 session.getPlayerBattleStatsProvider() 1 处");
        assertTrue(assembler.contains("new SightSystem(residualFacade, lookupGateway, lookupGateway,"),
            "SightSystem 的 outbound SHALL 由门面注入");
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while ((from = source.indexOf(token, from)) >= 0) {
            total++;
            from += token.length();
        }
        return total;
    }

    private static int countWord(String source, String word) {
        Matcher matcher = Pattern.compile("\\b" + word + "\\b").matcher(source);
        int total = 0;
        while (matcher.find()) {
            total++;
        }
        return total;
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
