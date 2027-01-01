package com.gzc.just.play.last.war.sceneserver.ai.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleNpc;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/** 建筑 AI 半径来自 NPCCfg，且 SNPCCfg 普攻技能配置链不得回退的门禁。 */
@DisplayName("建筑 AI 索敌攻击半径验收")
class BattleBuildingAiRangeTest {

    /** 专用 typeId：避免污染 BattleSessions 共享的 UnitConfigManager 单例（生产 21004 会牵连视野测试）。 */
    private static final int BUILDING_TYPE_ID = 91021;
    private static final int SOLDIER_TYPE_ID = 91022;
    private static final float EXPECTED_RANGE = 1450.0f;
    /** 对齐 UnitCfgConsts.FP_INDEX_ATTACK_DIST = 6（包级私有，测试按下标显式写入）。 */
    private static final int FP_INDEX_ATTACK_DIST = 6;

    private BattleSession session;
    private UnitConfigManager unitConfigManager;
    private BattleAiFactory factory;

    @BeforeEach
    void setUp() {
        session = BattleSessions.create(9001L, "building-ai-range");
        unitConfigManager = session.getCapabilityBundle().getUnitConfig();
        factory = new BattleAiFactory(RobotNodeDeps.create(), new ProcessGameUnitQueryDao(),
            new GameUnitWriteDao(new SkillStateAccessImpl()), new ProcessPositionQueryDao());
    }

    @Test
    @DisplayName("buildingRangesFromNpcCfg：箭塔 21004 用 guardDist/attackDist=1450 覆盖默认 300/150")
    void buildingRangesShouldComeFromNpcCfg() {
        registerConfig(BUILDING_TYPE_ID, 3, 1450, 1450);

        AIConfig config = factory.createForUnit(newNpc(4L, BUILDING_TYPE_ID)).getConfig();

        assertEquals(EXPECTED_RANGE, config.getDetectionRange(),
            "建筑索敌半径 SHALL 对齐 C++ CSSNPC::GetSight()=n32GuardDist");
        assertEquals(EXPECTED_RANGE, config.getAttackRange(),
            "建筑开火距离 SHALL 对齐 C++ SFightProperty::n32AttackDist");
        assertFalse(config.isCanChase(), "建筑 SHALL 保持站桩开火（CSSAI_Building 不移动）");
    }

    @Test
    @DisplayName("nonBuildingUntouched：士兵 AI 不受建筑半径覆盖影响")
    void nonBuildingShouldKeepItsOwnConfig() {
        registerConfig(SOLDIER_TYPE_ID, 2, 1450, 1450);

        AIConfig actual = factory.createForUnit(newNpc(120L, SOLDIER_TYPE_ID)).getConfig();
        AIConfig expected = new AiConfigFactory().createSoldierDefault();

        assertEquals(expected.getDetectionRange(), actual.getDetectionRange());
        assertEquals(expected.getAttackRange(), actual.getAttackRange());
        assertTrue(actual.isCanChase());
    }

    @Test
    @DisplayName("missingOrZeroConfigFallsBack：配置缺失或为 0 时保留默认 300/150")
    void missingOrZeroConfigShouldFallBackToDefaults() {
        AIConfig defaults = new AiConfigFactory().createBuildingDefault();

        AIConfig missing = factory.createForUnit(newNpc(4L, BUILDING_TYPE_ID)).getConfig();
        assertEquals(defaults.getDetectionRange(), missing.getDetectionRange());
        assertEquals(defaults.getAttackRange(), missing.getAttackRange());

        registerConfig(BUILDING_TYPE_ID, 3, 0, 0);
        AIConfig zero = factory.createForUnit(newNpc(5L, BUILDING_TYPE_ID)).getConfig();
        assertEquals(defaults.getDetectionRange(), zero.getDetectionRange());
        assertEquals(defaults.getAttackRange(), zero.getAttackRange());
    }

    @Test
    @DisplayName("wiringLocked：工厂按 UnitConfig 覆盖两个半径的接线源码锁")
    void factoryWiringShouldBeLocked() throws IOException {
        String source = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "ai/factory/BattleAiFactory.java");
        assertTrue(source.contains("applyBuildingRanges(config, npc)"));
        assertTrue(source.contains("config.setDetectionRange(unitCfg.guardDist)"));
        assertTrue(source.contains("config.setAttackRange(unitCfg.getBaseAttackDist())"));
        assertTrue(source.contains("npc.getBattleSession()"));
    }

    @Test
    @DisplayName("snpCfgChainLocked：G2 配置链回归保护（下发→解码→普攻技能解析）")
    void snpCfgChainShouldBeLocked() throws IOException {
        String csCfg = read("central-server/src/main/java/com/gzc/just/play/last/war/centralserver/"
            + "config/cs/CsCfgManager.java");
        assertTrue(csCfg.contains("cfg.skillList[i - 1] = CfgXml.intOf(info, \"un32SkillType\" + i, 0)"));
        assertTrue(csCfg.contains("cfg.guardDist = CfgXml.intOf(info, \"n32GuardDist\", 0)"));

        String unitCfg = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "config/UnitConfigManager.java");
        assertTrue(unitCfg.contains("cfg.npcSkillList = src.skillList.clone()"));
        assertTrue(unitCfg.contains("cfg.guardDist = src.guardDist"));

        String skillCfg = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "config/SkillConfigManager.java");
        assertTrue(skillCfg.contains("boolean normalAttack = src.ifNomalAttack"));
        assertTrue(skillCfg.contains("cfg.setNormalAttack(normalAttack)"));

        String autoAttack = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/system/HeroAutoAttackService.java");
        assertTrue(autoAttack.contains("slots = (npcCfg != null) ? npcCfg.npcSkillList : null"));

        String npcCfgXml = read("central-server/src/main/resources/CSBattleMgr/NPCCfg.xml");
        assertTrue(npcCfgXml.contains("<un32SkillType1>1150501</un32SkillType1>"));
        assertTrue(npcCfgXml.contains("<n32GuardDist>1450</n32GuardDist>"));
        String skillCfgXml = read("central-server/src/main/resources/CSBattleMgr/NewSkill/SkillCfg_manager.xml");
        assertTrue(skillCfgXml.contains("<bIfNormalAttack>1</bIfNormalAttack>"));
    }

    private void registerConfig(int typeId, int npcCate, int guardDist, int attackDist) {
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = npcCate;
        cfg.guardDist = guardDist;
        cfg.baseFp[FP_INDEX_ATTACK_DIST] = attackDist;
        unitConfigManager.registerNpcConfig(typeId, cfg);
    }

    private NPC newNpc(long objGuid, int typeId) {
        NPC npc = new BattleNpc(objGuid, typeId, "npc-" + typeId, GameObjectCamp.CAMP_1,
            2000, 0, 30, 10, 0, session.getCapabilityBundle());
        npc.setObjectType(typeId == BUILDING_TYPE_ID ? GameObjectType.BUILDING : GameObjectType.SOLDIER);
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
