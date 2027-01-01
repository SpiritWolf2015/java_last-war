package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.effect.FlyEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 阶段 C 4.1a' 源码锁：SkillEffect / FlyEffect 按能力域收窄，不再声明聚合契约。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。本批只覆盖效果链两个类；
 * 4.3 的 RuntimeObjectContextNarrowingTest 待 4.1a~4.1c 全部完成后统一验收。
 */
@DisplayName("SkillEffect 链按能力域收窄")
class SkillEffectChainNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String TEST =
        "scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String SKILL_EFFECT = MAIN + "skill/SkillEffect.java";

    private static final String FLY_EFFECT = MAIN + "effect/FlyEffect.java";

    private static final String BATTLE_SESSION = MAIN + "battle/manager/BattleSession.java";

    private static final String EFFECT_FACTORY = MAIN + "effect/factory/BattleEffectFactory.java";

    private static final String SKILL_EFFECT_FACTORY = MAIN + "skill/SkillEffectFactory.java";

    private static final String ASSEMBLER = MAIN + "battle/di/BattleGraphInitializer.java";

    private static final String CONTEXT_MODULE = MAIN + "battle/di/BattleContextModule.java";

    private static final String FLY_EFFECT_TEST = TEST + "effect/FlyEffectTest.java";

    @Test
    @DisplayName("runtimeObjectNarrowed：SkillEffect 与 FlyEffect 零聚合契约残留")
    void runtimeObjectNarrowed_effectClassesDeclareNoAggregateContract() throws IOException {
        for (String path : new String[] {SKILL_EFFECT, FLY_EFFECT}) {
            String source = read(path);
            assertFalse(source.contains("BattleCapabilityBundle"),
                path + " SHALL NOT 声明或 import 聚合契约 BattleCapabilityBundle");
            assertFalse(source.contains("boundSession"), path + " 的聚合引用字段 SHALL 删除");
            assertFalse(source.contains("bindBattleSession"), path + " 的聚合绑定入口 SHALL 删除");
            assertFalse(source.contains("resolveBattleSession"), path + " 的聚合解析器 SHALL 删除");
        }
        assertTrue(read(SKILL_EFFECT).contains("protected BattleEffectChainAccess effectChain;"),
            "基类字段 SHALL 收窄为效果链窄接口");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：4 处局部变量静态类型对齐窄接口，回退语义逐字保持")
    void runtimeObjectNarrowed_localVariablesUseNarrowInterfaces() throws IOException {
        String source = read(SKILL_EFFECT);
        assertEquals(4, count(source, "BattleEffectChainAccess session ="),
            "3 处 resolveEffectChain + 1 处 getEffectChain SHALL 全部收窄");
        assertEquals(3, count(source, "= resolveEffectChain();"),
            "基类 3 处链展开 SHALL 走显式绑定的效果链能力");
        assertEquals(2, count(source, "caster.getBattleSession()"),
            "triggerNextEffects 与 resolveEffectChain 的原有回退来源 SHALL 逐字保持（D4）");
        assertTrue(source.contains("return caster.getBattleSession();"),
            "resolveEffectChain 的回退 SHALL 保留，返回值向上转型为效果链窄接口");
        assertFalse(source.contains("BattleCapabilityBundle session"),
            "局部变量 SHALL NOT 声明为聚合契约");
        assertEquals(8, count(source, "BattleEffectChainAccess"),
            "import + 字段 + 绑定首参 + 解析器返回类型 + 4 处局部变量声明 SHALL 恰好按需出现");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：bindBattleContext 恰好接收 5 个窄接口，FlyEffect 覆写")
    void runtimeObjectNarrowed_bindingMethodTakesFiveNarrowInterfaces() throws Exception {
        Class<?>[] signature = new Class<?>[] {BattleEffectChainAccess.class,
            BattleIdentityAccess.class, BattleOutboundGateway.class, BattleUnitLookup.class,
            BattleNotifyGateway.class};
        assertNotNull(SkillEffect.class.getDeclaredMethod("bindBattleContext", signature));
        assertNotNull(FlyEffect.class.getDeclaredMethod("bindBattleContext", signature),
            "FlyEffect SHALL 覆写绑定方法以保存 4 项能力");
        for (String removed : new String[] {"bindBattleSession", "resolveBattleSession"}) {
            boolean found = false;
            for (Method method : SkillEffect.class.getDeclaredMethods()) {
                if (method.getName().equals(removed)) {
                    found = true;
                }
            }
            assertFalse(found, removed + " SHALL 删除");
        }
        assertNotNull(SkillEffect.class.getDeclaredMethod("resolveEffectChain"));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：FlyEffect 4 字段由绑定注入同一批窄接口实例")
    void runtimeObjectNarrowed_flyEffectFieldsReceiveInjectedInstances() throws Exception {
        BattleEffectChainAccess chain = mock(BattleEffectChainAccess.class);
        BattleIdentityAccess identity = mock(BattleIdentityAccess.class);
        BattleOutboundGateway outbound = mock(BattleOutboundGateway.class);
        BattleUnitLookup unitLookup = mock(BattleUnitLookup.class);
        BattleNotifyGateway notifyGateway = mock(BattleNotifyGateway.class);
        FlyEffect fly = new FlyEffect(null, null, Collections.emptyList(), 0L, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindBattleContext(chain, identity, outbound, unitLookup, notifyGateway);

        assertSame(identity, field(fly, "identity"));
        assertSame(outbound, field(fly, "outbound"));
        assertSame(unitLookup, field(fly, "unitLookup"));
        assertSame(notifyGateway, field(fly, "notifyGateway"));
        Field chainField = SkillEffect.class.getDeclaredField("effectChain");
        chainField.setAccessible(true);
        assertSame(chain, chainField.get(fly), "基类效果链能力 SHALL 由 super 绑定");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：工厂构造链零改动，避开 Dagger provider 硬阻断")
    void runtimeObjectNarrowed_factoryChainRemainsParameterless() throws IOException {
        assertTrue(read(EFFECT_FACTORY).contains("new SkillEffectFactory()"),
            "SkillEffectFactory SHALL 保持无参内部创建");
        assertTrue(read(SKILL_EFFECT_FACTORY).contains("FlyEffect(config, caster, targets,"),
            "FlyEffect SHALL 保持 4 参构造，13 处测试构造点零改动");
        assertTrue(read(ASSEMBLER).contains("this.effectFactory = graphBattleEffectFactory;"),
            "初始化阶段 SHALL 持有图构造的效果工厂");
        assertTrue(read(EFFECT_FACTORY).contains("@Inject"),
            "效果工厂 SHALL 由 @BattleScope @Inject 构造入图，不再经 provider 手工创建");
        assertFalse(read(EFFECT_FACTORY).contains("bindBattleContext"),
            "工厂 SHALL NOT 承担窄接口注入职责");
        assertFalse(read(SKILL_EFFECT_FACTORY).contains("bindBattleContext"),
            "工厂 SHALL NOT 承担窄接口注入职责");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：根对象与测试子类均按 5 窄接口绑定")
    void runtimeObjectNarrowed_bindingSitesUseFiveNarrowArguments() throws IOException {
        String session = read(BATTLE_SESSION);
        assertTrue(session.contains("effect.bindBattleContext(getCapabilityBundle(), getCapabilityBundle(),"),
            "v3：addEffect SHALL 经能力发布承载者绑定 5 项能力视图");
        assertFalse(session.contains("bindBattleContext(this, this, this, this, this)"),
            "v3：根对象 SHALL NOT 再以自身作为能力视图绑定");
        assertFalse(session.contains("bindBattleSession"),
            "对称断言：聚合绑定入口 SHALL 消除");
        String test = read(FLY_EFFECT_TEST);
        assertEquals(0, count(test, "effect.bindBattleContext("),
            "批 5：FlyEffectTest 收敛到图构造 session 后，能力视图绑定 SHALL 由根对象原生 addEffect 承担");
        assertFalse(test.contains("bindBattleSession"),
            "对称断言：测试子类 SHALL NOT 保留聚合绑定入口");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：显式绑定优先、caster 回退与空值语义不变")
    void runtimeObjectNarrowed_resolveEffectChainKeepsFallbackSemantics() throws Exception {
        BattleEffectChainAccess chain = mock(BattleEffectChainAccess.class);
        FlyEffect fly = new FlyEffect(null, null, Collections.emptyList(), 0L, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindBattleContext(chain, null, null, null, null);
        Method resolve = SkillEffect.class.getDeclaredMethod("resolveEffectChain");
        resolve.setAccessible(true);
        assertSame(chain, resolve.invoke(fly), "显式绑定 SHALL 优先");

        FlyEffect unbound = new FlyEffect(null, null, Collections.emptyList(), 0L, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        assertNull(resolve.invoke(unbound), "caster 为空时 SHALL 返回 null");

        GameUnit caster = mock(GameUnit.class);
        BattleCapabilityBundle view = mock(BattleCapabilityBundle.class);
        when(caster.getBattleSession()).thenReturn(view);
        FlyEffect fallback = new FlyEffect(null, caster, Collections.emptyList(), 0L, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        assertSame(view, resolve.invoke(fallback),
            "未绑定 SHALL 回退到 caster.getBattleSession()，向上转型为效果链窄接口");
        assertNotNull(caster.getBattleSession(),
            "对称断言：回退入口本身仍可用，行为等价");
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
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
