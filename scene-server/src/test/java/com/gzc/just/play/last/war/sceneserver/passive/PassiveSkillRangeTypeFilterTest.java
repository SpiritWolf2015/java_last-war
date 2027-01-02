package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;

/**
 * 被动技能射程类型过滤门禁（change port-passive-skill-range-type-filter 的 S1 / S2 / S3 / S4）。
 *
 * <p>口径按 2026-11-24 用户裁定「严格对齐 C++」：过滤条件照抄
 * SSPassiveSkillMgr.cpp:117-118，attackWay=0（Building）对 NEAR/RANGE 被动也拒绝；
 * 仅 Java 特有的「配置入口 / 单位配置取不到」兜底放行。
 */
@DisplayName("被动技能射程类型过滤门禁")
class PassiveSkillRangeTypeFilterTest {

    private static final int PASSIVE_ID = 91001;

    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static final String MANAGER_SRC =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/passive/PassiveSkillManager.java";

    /** S1：下发的 rangeType 能读到，缺省为 ALL(0)。 */
    @Test
    @DisplayName("S1 配置承接")
    void scenarioS1_configRangeTypeIsCarried() {
        PassiveSkillConfigManager passive =
            new PassiveSkillConfigManager(new ProcessPassiveEffectConfigQueryDao(),
                new PassiveSkillTriggerTypeService(), PassiveConfigServices.EFFECT, PassiveConfigServices.SKILL,
                    BattleValueFactoryServices.DAO, new PassiveSkillConfigStoreImpl());
        ReflectionTestUtils.setField(passive, "codec", CODEC);

        SPassiveSkillCfg skill = new SPassiveSkillCfg();
        skill.passiveSkillID = PASSIVE_ID;
        skill.rangeType = PassiveSkillRangeType.RANGE.getValue();
        passive.loadPassitiveSkillCfgList(CSToSS.NotifyPassitiveSkillCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList)
            .addCfgBytes(ByteString.copyFrom(CODEC.encode(skill)))
            .build());

        PassiveSkillConfig cfg = passive.getConfig(PASSIVE_ID);
        assertNotNull(cfg, "decoded passive config must be registered");
        assertEquals(PassiveSkillRangeType.RANGE.getValue(), cfg.getRangeType(),
            "rangeType must be carried from SPassiveSkillCfg");
        assertEquals(PassiveSkillRangeType.ALL.getValue(), new PassiveSkillConfig().getRangeType(),
            "missing rangeType must default to ALL");
    }

    /** S2：ALL 不限制、匹配放行、不匹配拒绝；attackWay=0 按 C++ 拒绝。 */
    @Test
    @DisplayName("S2 过滤分支")
    void scenarioS2_rangeTypeFilteringBranches() {
        assertMounted(true, PassiveSkillRangeType.ALL.getValue(), 0);
        assertMounted(true, PassiveSkillRangeType.ALL.getValue(), PassiveSkillRangeType.RANGE.getValue());
        assertMounted(true, PassiveSkillRangeType.NEAR.getValue(), PassiveSkillRangeType.NEAR.getValue());
        assertMounted(true, PassiveSkillRangeType.RANGE.getValue(), PassiveSkillRangeType.RANGE.getValue());
        assertMounted(false, PassiveSkillRangeType.NEAR.getValue(), PassiveSkillRangeType.RANGE.getValue());
        assertMounted(false, PassiveSkillRangeType.RANGE.getValue(), PassiveSkillRangeType.NEAR.getValue());
        assertMounted(false, PassiveSkillRangeType.NEAR.getValue(), 0);
        assertMounted(false, PassiveSkillRangeType.RANGE.getValue(), 0);
        assertMounted(true, 3, PassiveSkillRangeType.NEAR.getValue());
    }

    /** S3：配置入口或单位配置取不到时放行且 SHALL NOT 抛异常。 */
    @Test
    @DisplayName("S3 兜底放行")
    void scenarioS3_missingConfigDoesNotBlock() {
        BattleSession session = newSession();
        GameUnit owner = newOwner(session);
        PassiveSkillConfigManager cfgMgr = cfgManager(PassiveSkillRangeType.NEAR.getValue());

        BattleConfigLookup noUnitLookup = mock(BattleConfigLookup.class);
        when(noUnitLookup.getPassiveSkillConfig()).thenReturn(cfgMgr);
        when(noUnitLookup.getUnitConfig()).thenReturn(null);
        PassiveSkillManager noUnitMgr = new PassiveSkillManager(session.getCapabilityBundle(),
            noUnitLookup,
                        session.getCapabilityBundle(), session.getCapabilityBundle(),
                PassiveConfigServices.SKILL,
                new ProcessPassiveSkillConfigQueryDao(), new ProcessGameUnitQueryDao());
        assertTrue(noUnitMgr.addPassiveSkill(owner, PASSIVE_ID, 1000L) != 0,
            "null getUnitConfig() must not block mounting");

        UnitConfigManager emptyUnitCfg = mock(UnitConfigManager.class);
        when(emptyUnitCfg.getConfig(any(GameUnit.class))).thenReturn(null);
        BattleConfigLookup noCfgLookup = mock(BattleConfigLookup.class);
        when(noCfgLookup.getPassiveSkillConfig()).thenReturn(cfgMgr);
        when(noCfgLookup.getUnitConfig()).thenReturn(emptyUnitCfg);
        PassiveSkillManager noCfgMgr = new PassiveSkillManager(session.getCapabilityBundle(),
            noCfgLookup,
                        session.getCapabilityBundle(), session.getCapabilityBundle(),
                PassiveConfigServices.SKILL,
                new ProcessPassiveSkillConfigQueryDao(), new ProcessGameUnitQueryDao());
        assertTrue(noCfgMgr.addPassiveSkill(owner, PASSIVE_ID, 1000L) != 0,
            "null UnitConfig must not block mounting and must not throw");
    }

    /** S4：拒绝时留下含三字段的 debug 日志，且过滤发生在创建实例之前、兜底分支齐备。 */
    @Test
    @DisplayName("S4 诊断日志与源码形态")
    void scenarioS4_rejectionLeavesDiagnosticLog() throws IOException {
        String src = read(MANAGER_SRC);
        assertTrue(src.contains("passiveSkill blocked by rangeType: id={} rangeType={} ownerAttackWay={}"),
            "rejection must log passiveSkillId / rangeType / ownerAttackWay");
        assertTrue(src.contains("if (configLookup == null)"), "configLookup fallback must exist");
        assertTrue(src.contains("if (unitConfigManager == null)"), "getUnitConfig fallback must exist");
        assertTrue(src.contains("if (unitConfig == null)"), "UnitConfig fallback must exist");
        assertTrue(src.indexOf("isRangeTypeAllowed") < src.indexOf("createPassiveSkillInstance"),
            "range filter must run before creating the passive instance");
    }

    /** 构造一次挂载并断言返回 uid 与实例注册状态。 */
    private static void assertMounted(boolean expected, int rangeType, int attackWay) {
        BattleSession session = newSession();
        GameUnit owner = newOwner(session);
        PassiveSkillManager pm = manager(session, cfgManager(rangeType), unitCfgManager(attackWay));

        long uid = pm.addPassiveSkill(owner, PASSIVE_ID, 1000L);
        if (expected) {
            assertTrue(uid != 0, "mount must return non-zero uid for rangeType=" + rangeType
                + " attackWay=" + attackWay);
            assertTrue(pm.snapshotInstances().containsKey(uid), "instance must be registered");
        } else {
            assertEquals(0L, uid, "mount must be rejected for rangeType=" + rangeType
                + " attackWay=" + attackWay);
            assertTrue(pm.snapshotInstances().isEmpty(), "no instance may be created on rejection");
        }
    }

    private static BattleSession newSession() {
        return BattleSessions.create(7L, "range-type");
    }

    private static GameUnit newOwner(BattleSession session) {
        GameUnit owner = new PassiveSkillSystemTest.TestGameUnit(
            1001L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 100, 50, 100, session);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);
        return owner;
    }

    private static PassiveSkillConfigManager cfgManager(int rangeType) {
        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(PASSIVE_ID);
        cfg.setRangeType(rangeType);
        PassiveConfigServices.SKILL.addTriggerType(cfg, PassiveSkillTriggerType.SKILL_HURT);
        PassiveConfigServices.SKILL.setTriggerRatePermille(cfg, 1000);
        PassiveSkillConfigManager cfgMgr =
            new PassiveSkillConfigManager(new ProcessPassiveEffectConfigQueryDao(),
                new PassiveSkillTriggerTypeService(), PassiveConfigServices.EFFECT, PassiveConfigServices.SKILL,
                    BattleValueFactoryServices.DAO, new PassiveSkillConfigStoreImpl());
        cfgMgr.register(cfg);
        return cfgMgr;
    }

    private static UnitConfigManager unitCfgManager(int attackWay) {
        UnitConfig unitCfg = new UnitConfig();
        unitCfg.attackWay = attackWay;
        UnitConfigManager mgr = mock(UnitConfigManager.class);
        when(mgr.getConfig(any(GameUnit.class))).thenReturn(unitCfg);
        return mgr;
    }

    private static PassiveSkillManager manager(BattleSession session,
        PassiveSkillConfigManager cfgMgr, UnitConfigManager unitCfgMgr) {
        BattleConfigLookup lookup = mock(BattleConfigLookup.class);
        when(lookup.getPassiveSkillConfig()).thenReturn(cfgMgr);
        when(lookup.getUnitConfig()).thenReturn(unitCfgMgr);
        return new PassiveSkillManager(session.getCapabilityBundle(), lookup,
                        session.getCapabilityBundle(), session.getCapabilityBundle(),
                PassiveConfigServices.SKILL,
                new ProcessPassiveSkillConfigQueryDao(), new ProcessGameUnitQueryDao());
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + path, e);
        }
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
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }
}
