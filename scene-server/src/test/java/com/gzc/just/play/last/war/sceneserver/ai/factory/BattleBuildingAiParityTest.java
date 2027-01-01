package com.gzc.just.play.last.war.sceneserver.ai.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.NpcStrategyType;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleNpc;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/** 建筑 AI 开火节流来自普攻技能 CD、释放距离计入目标原始碰撞半径且严格小于的门禁。 */
@DisplayName("建筑 AI 开火节流与释放距离边界验收")
class BattleBuildingAiParityTest {

    /** 专用 typeId / skillId：避免污染 BattleSessions 进程级共享的配置管理器。 */
    private static final int BUILDING_TYPE_ID = 91041;
    private static final int SOLDIER_TYPE_ID = 91042;
    private static final int TARGET_TYPE_ID = 91043;
    private static final int CS_CFG_TYPE_ID = 91044;
    private static final int SKILL_ID = 9150501;
    private static final int NON_NORMAL_SKILL_ID = 9150502;
    private static final int ZERO_CD_SKILL_ID = 9150503;
    private static final int EXPECTED_INTERVAL = 1300;
    private static final long DEFAULT_INTERVAL = 1000L;
    /** 对齐 UnitCfgConsts.FP_INDEX_ATTACK_DIST = 6（包级私有，测试按下标显式写入）。 */
    private static final int FP_INDEX_ATTACK_DIST = 6;
    private static final float ATTACK_RANGE = 1450.0f;
    private static final int RAW_COLLIDE_RADIUS = 150;

    private BattleSession session;
    private UnitConfigManager unitConfigManager;
    private SkillConfigManager skillConfigManager;
    private BattleAiFactory factory;

    @BeforeEach
    void setUp() {
        session = BattleSessions.create(9100L, "building-ai-parity");
        unitConfigManager = session.getCapabilityBundle().getUnitConfig();
        skillConfigManager = session.getCapabilityBundle().getSkillConfig();
        factory = new BattleAiFactory(RobotNodeDeps.create(), new ProcessGameUnitQueryDao(),
            new GameUnitWriteDao(new SkillStateAccessImpl()), new ProcessPositionQueryDao());
    }

    @Test
    @DisplayName("attackIntervalFromSkillCooldown：建筑 AI 节流值取普攻技能 CD=1300，非建筑不受影响")
    void attackIntervalShouldComeFromNormalAttackSkillCooldown() {
        registerNpcConfig(BUILDING_TYPE_ID, 3, SKILL_ID);
        registerSkill(SKILL_ID, true, EXPECTED_INTERVAL);

        AIConfig building = factory.createForUnit(newNpc(4L, BUILDING_TYPE_ID,
            GameObjectType.BUILDING)).getConfig();

        assertEquals(EXPECTED_INTERVAL, building.getAttackInterval(),
            "建筑 AI 节流值 SHALL 对齐 C++ CSSSkill::IfSkillUsable 的 n32CoolDown=1300");
        assertEquals(ATTACK_RANGE, building.getAttackRange(),
            "本轮 SHALL NOT 回退上一轮的 NPCCfg 攻击半径覆盖");
        assertFalse(building.isCanChase(), "建筑 SHALL 保持站桩开火");

        registerNpcConfig(SOLDIER_TYPE_ID, 2, SKILL_ID);
        AIConfig soldier = factory.createForUnit(newNpc(120L, SOLDIER_TYPE_ID,
            GameObjectType.SOLDIER)).getConfig();
        assertEquals(new AiConfigFactory().createSoldierDefault().getAttackInterval(), soldier.getAttackInterval(),
            "非建筑策略 SHALL NOT 被技能 CD 覆盖");
    }

    @Test
    @DisplayName("cooldownFallback：冷却为 0 / 非普攻 / 技能配置缺失时保留默认 1000ms")
    void missingOrZeroCooldownShouldKeepDefaultInterval() {
        registerNpcConfig(BUILDING_TYPE_ID, 3, ZERO_CD_SKILL_ID);
        registerSkill(ZERO_CD_SKILL_ID, true, 0);
        assertEquals(DEFAULT_INTERVAL, attackIntervalOf(BUILDING_TYPE_ID), "冷却为 0 时 SHALL 保留默认节流值");

        registerNpcConfig(BUILDING_TYPE_ID, 3, NON_NORMAL_SKILL_ID);
        registerSkill(NON_NORMAL_SKILL_ID, false, EXPECTED_INTERVAL);
        assertEquals(DEFAULT_INTERVAL, attackIntervalOf(BUILDING_TYPE_ID), "非普攻技能 SHALL NOT 提供节流值");

        registerNpcConfig(BUILDING_TYPE_ID, 3, 9150599);
        assertEquals(DEFAULT_INTERVAL, attackIntervalOf(BUILDING_TYPE_ID), "技能配置缺失 SHALL 保留默认节流值");

        UnitConfig cfg = unitConfigManager.getNpcConfigByTypeId(BUILDING_TYPE_ID);
        cfg.npcSkillList = null;
        assertEquals(DEFAULT_INTERVAL, attackIntervalOf(BUILDING_TYPE_ID), "技能槽为空 SHALL 保留默认节流值");
    }

    @Test
    @DisplayName("rawCollisionRadius：SNPCCfg 原始碰撞半径保留，世界半径仍按除以 100 计算")
    void rawCollisionRadiusShouldKeepOriginalCsValue() {
        UnitConfig cfg = loadSingleNpcCfg(CS_CFG_TYPE_ID, RAW_COLLIDE_RADIUS);

        assertEquals(RAW_COLLIDE_RADIUS, cfg.rawCollisionRadius,
            "SHALL 保留 C++ GetObjCollideRadius 原始值，供 IfInReleaseSkillRange 距离加成使用");
        assertEquals(1.50, cfg.collisionRadius, 1e-9,
            "既有世界半径 SHALL NOT 被改动（150/100）");
        assertEquals(SKILL_ID, cfg.npcSkillList[0], "SNPCCfg 技能槽解码 SHALL 保持可用");

        UnitConfig zero = loadSingleNpcCfg(91045, 0);
        assertEquals(0, zero.rawCollisionRadius);
        assertEquals(0.0, zero.collisionRadius, 1e-9);

        UnitConfig negative = loadSingleNpcCfg(91046, -1);
        assertEquals(0, negative.rawCollisionRadius, "负值 SHALL 收敛为 0");
        assertEquals(0.0, negative.collisionRadius, 1e-9);
    }

    @Test
    @DisplayName("buildingRangeBoundary：BUILDING 用 attackRange + 目标原始半径且严格小于（CanWatch）")
    void buildingAttackRangeShouldIncludeTargetRadiusAndBeStrict() throws Exception {
        registerNpcConfig(TARGET_TYPE_ID, 2, 0);
        UnitConfig targetCfg = unitConfigManager.getNpcConfigByTypeId(TARGET_TYPE_ID);
        targetCfg.rawCollisionRadius = RAW_COLLIDE_RADIUS;

        AIConfig cfg = new AiConfigFactory().createBuildingDefault();
        cfg.setAttackRange(ATTACK_RANGE);
        NPC owner = newNpc(4L, BUILDING_TYPE_ID, GameObjectType.BUILDING);
        AiBehaviorService ai = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(), new ProcessGameUnitQueryDao(),
                new GameUnitWriteDao(new SkillStateAccessImpl()), new ProcessPositionQueryDao());
        assertEquals(NpcStrategyType.BUILDING, ai.getNpcStrategyType());
        NPC target = newNpc(9L, TARGET_TYPE_ID, GameObjectType.SOLDIER);

        float extended = ATTACK_RANGE + RAW_COLLIDE_RADIUS;
        assertTrue(inAttackRange(ai, target, ATTACK_RANGE), "1450 在 1450+150 内应准入");
        assertTrue(inAttackRange(ai, target, extended - 0.1f), "边界内侧应准入");
        assertFalse(inAttackRange(ai, target, extended), "SHALL 严格小于（对齐 CanWatch 的 dx²+dz² < r²）");
        assertFalse(inAttackRange(ai, target, extended + 0.1f), "超出射程应拒绝");

        targetCfg.rawCollisionRadius = 0;
        assertFalse(inAttackRange(ai, target, ATTACK_RANGE), "目标无原始半径时仍 SHALL 严格小于 1450");
        assertTrue(inAttackRange(ai, target, ATTACK_RANGE - 0.1f));
    }

    @Test
    @DisplayName("nonBuildingBoundary：非 BUILDING 策略逐字保持 distance <= attackRange")
    void nonBuildingShouldKeepInclusiveRangeBoundary() throws Exception {
        registerNpcConfig(TARGET_TYPE_ID, 2, 0);
        UnitConfig targetCfg = unitConfigManager.getNpcConfigByTypeId(TARGET_TYPE_ID);
        targetCfg.rawCollisionRadius = RAW_COLLIDE_RADIUS;

        AIConfig cfg = new AiConfigFactory().createSoldierDefault();
        cfg.setAttackRange(20f);
        NPC owner = newNpc(120L, SOLDIER_TYPE_ID, GameObjectType.SOLDIER);
        AiBehaviorService ai = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(), new ProcessGameUnitQueryDao(),
                new GameUnitWriteDao(new SkillStateAccessImpl()), new ProcessPositionQueryDao());
        assertEquals(NpcStrategyType.SOLDIER, ai.getNpcStrategyType());
        NPC target = newNpc(121L, TARGET_TYPE_ID, GameObjectType.SOLDIER);

        assertTrue(inAttackRange(ai, target, 20f), "非 BUILDING SHALL 保留 <= 边界");
        assertFalse(inAttackRange(ai, target, 20.01f), "超出攻击距离应拒绝");
        assertFalse(inAttackRange(ai, target, 20f + RAW_COLLIDE_RADIUS),
            "非 BUILDING SHALL NOT 追加目标碰撞半径");
    }

    @Test
    @DisplayName("wiringLocked：CD 驱动、原始半径、距离边界的接线源码锁")
    void parityWiringShouldBeLocked() throws IOException {
        String factorySrc = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "ai/factory/BattleAiFactory.java");
        assertTrue(factorySrc.contains("applyAttackIntervalFromSkill(config, lookup, unitCfg)"));
        assertTrue(factorySrc.contains("skillCfg.isNormalAttack() && skillCfg.getCooldownTime() > 0"));
        assertTrue(factorySrc.contains("config.setAttackInterval(skillCfg.getCooldownTime())"));

        String unitCfgManager = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "config/UnitConfigManager.java");
        assertTrue(unitCfgManager.contains("cfg.rawCollisionRadius = Math.max(0, src.collideRadius)"));
        String unitCfg = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "config/UnitConfig.java");
        assertTrue(unitCfg.contains("public int rawCollisionRadius"));

        String behavior = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "process/AiBehaviorService.java");
        assertTrue(behavior.contains("private boolean isInAttackRange(GameUnit target, float distance)"));
        assertTrue(behavior.contains("range += targetCfg.rawCollisionRadius"));
        assertTrue(behavior.contains("return distance < range"));
        assertTrue(behavior.contains("return distance <= config.getAttackRange()"));
        assertTrue(behavior.contains("isInAttackRange(enemy, getDistance(owner, enemy))"));
        assertTrue(behavior.contains("!isInAttackRange(currentTarget, distance)"));
        assertTrue(behavior.contains("config.isCanChase() ?"), "canChase=true 的 chaseRange 分支 SHALL 保留");
    }

    @Test
    @DisplayName("cppCfgValuesLocked：C++ 侧 1300ms 冷却与 150 碰撞半径的配置事实锁")
    void cppConfigValuesShouldBeLocked() throws IOException {
        String skillCfgXml = read("central-server/src/main/resources/CSBattleMgr/NewSkill/SkillCfg_manager.xml");
        assertTrue(skillCfgXml.contains("<n32CoolDown>1300</n32CoolDown>"));
        assertTrue(skillCfgXml.contains("<bIfNormalAttack>1</bIfNormalAttack>"));
        String npcCfgXml = read("central-server/src/main/resources/CSBattleMgr/NPCCfg.xml");
        assertTrue(npcCfgXml.contains("<n32CollideRadius>150</n32CollideRadius>"));
        assertTrue(npcCfgXml.contains("<n32AttackDist>1450</n32AttackDist>"));
        String skillCfgManager = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "config/SkillConfigManager.java");
        assertTrue(skillCfgManager.contains("cfg.setCooldownTime(Math.max(0, cooldownMs))"),
            "技能层 isInCooldown 的 1300ms 兜底 SHALL NOT 回退");
    }

    private long attackIntervalOf(int typeId) {
        return factory.createForUnit(newNpc(4L, typeId, GameObjectType.BUILDING)).getConfig().getAttackInterval();
    }

    private void registerSkill(int skillId, boolean normalAttack, int cooldownMs) {
        SkillConfig cfg = new SkillConfig(skillId, "test-skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setNormalAttack(normalAttack);
        cfg.setCooldownTime(cooldownMs);
        skillConfigManager.addSkillConfig(cfg);
    }

    private void registerNpcConfig(int typeId, int npcCate, int normalAttackSkillId) {
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = npcCate;
        cfg.guardDist = (int) ATTACK_RANGE;
        cfg.baseFp[FP_INDEX_ATTACK_DIST] = (int) ATTACK_RANGE;
        cfg.npcSkillList = new int[] {normalAttackSkillId, 0, 0, 0, 0};
        unitConfigManager.registerNpcConfig(typeId, cfg);
    }

    /** 走真实 CS→SS 解码链：codec.encode(SNPCCfg) → loadNpcCfgList → getNpcConfigByTypeId。 */
    private static UnitConfig loadSingleNpcCfg(int typeId, int collideRadius) {
        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        UnitConfigManager mgr = new UnitConfigManager(codec);
        SNPCCfg src = new SNPCCfg();
        src.eOT = typeId;
        src.npcCate = 3;
        src.collideRadius = collideRadius;
        src.skillList[0] = SKILL_ID;
        CSToSS.NotifyNPCCfgList msg = CSToSS.NotifyNPCCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(src)))
            .build();
        mgr.loadNpcCfgList(msg);
        UnitConfig cfg = mgr.getNpcConfigByTypeId(typeId);
        assertNotNull(cfg, "SNPCCfg 应成功解码并注册");
        return cfg;
    }

    private static boolean inAttackRange(AiBehaviorService ai, GameUnit target, float distance) throws Exception {
        Method method = AiBehaviorService.class.getDeclaredMethod("isInAttackRange", GameUnit.class, float.class);
        method.setAccessible(true);
        return (boolean) method.invoke(ai, target, distance);
    }

    private NPC newNpc(long objGuid, int typeId, GameObjectType objectType) {
        NPC npc = new BattleNpc(objGuid, typeId, "npc-" + typeId, GameObjectCamp.CAMP_1,
            2000, 0, 30, 10, 0, session.getCapabilityBundle());
        npc.setObjectType(objectType);
        return npc;
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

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
