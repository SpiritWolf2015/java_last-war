package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 覆盖：配置驱动行为树中“常见 modelId”映射可用（避免因为某个 modelId 未实现导致整棵树回退硬编码）。
 */
public class RobotConfigDrivenModelIdMappingTest {

    /** 配置 payload 编解码器：SS 侧由 Spring 注入，单测里显式注入 */
    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static RobotAiConfigManager newRobotAiCfg() {
        RobotAiConfigManager mgr = new RobotAiConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private final RobotAiConfigManager aiCfg = newRobotAiCfg();

    @Test
    @DisplayName("RobotAICfg 常见 modelId 映射：配置树可构建")
    void configDrivenTreeShouldBuildWithExtendedModelIds() {
        // Root(Selector) -> Seq -> [条件...] -> [动作...]
        CSToSS.NotifyRobotAICfgList cfg = CSToSS.NotifyRobotAICfgList.newBuilder()
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 1, 0, 0, 0))
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 2, 0, 1, 1))

                // 条件：800xx
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 3, 80001, 2, 2)) // GameInStartTime
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 4, 80003, 2, 2)) // HasItemToBuy
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 5, 80032, 2, 2)) // HasEmptyAbsorbSlot
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 6, 80005, 2, 2)) // Control
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 7, 80011, 2, 2, 1)) // HeroNumLower(radiusFactor=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 8, 80012, 2, 2, 30)) // SelfHPLower(30%)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 9, 80014, 2, 2, 3)) // HaveSkillByType(enemy/allObject)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 10, 80017, 2, 2)) // NotSilence
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 11, 80034, 2, 2)) // PrepareSkill

                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 8, 80016, 2, 2)) // SkillHasCost
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 9, 80022, 2, 2, 1)) // SkillOutDist(mode=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 10, 80038, 2, 2)) // UsingSkill

                // P1：补齐高频/长尾节点（避免配置树因未实现回退硬编码）
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 11, 80025, 2, 2, 1, 2)) // HasTarget(radiusFactor=1,type=2)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 12, 80024, 2, 2, 30)) // EnemyHeroHPLower(30%)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 13, 80009, 2, 2)) // Attacking
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 14, 80013, 2, 2, 2, 1, 5)) // BeHurted(window=2s,source=any,>=5%)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 15, 80019, 2, 2, 1)) // NoEnemyHero(radiusFactor=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 16, 80026, 2, 2, 1)) // NoEnemy(radiusFactor=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 17, 80027, 2, 2)) // HasAbsorbMonster
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 18, 80033, 2, 2)) // Absorbing
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 19, 80044, 2, 2)) // HasCpForAbsorb
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 20, 80028, 2, 2, 1, 2)) // HasSelfAltar(radiusFactor=1, hasMonster)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 21, 80029, 2, 2, 50)) // Random(threshold=50)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 22, 80030, 2, 2, 3)) // LevelBigger(level>=3)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 23, 80031, 2, 2, 1)) // CpBigger(personalCp>=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 24, 80036, 2, 2)) // EnemyTargetHpLowerThanHit
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 25, 80040, 2, 2, 2, 1)) // NotBeHurt(window=2,source=any)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 26, 80041, 2, 2, 2)) // SkillTypeCheck(skillType=2)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 27, 80043, 2, 2)) // CheckAttackTarget
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 28, 80035, 2, 2)) // FullFury
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 29, 80039, 2, 2)) // HeroInSpring
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 30, 80042, 2, 2, 1)) // MonsterType(type=small)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 31, 80004, 2, 2)) // HasCpToBuyItem
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 32, 80008, 2, 2)) // Restrain
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 33, 80020, 2, 2, 1)) // FriendHeroHurted(radiusFactor=1)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 34, 80021, 2, 2, 1)) // EnemyHeroAttackFriendHero(radiusFactor=1)

                // 动作：900xx
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 100, 90001, 3, 2)) // Wait
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 101, 90004, 3, 2, 1001)) // TransHome(skillId as param0, mapping only)
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 102, 90002, 3, 2)) // BuyItem
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 103, 90009, 3, 2)) // Absorb
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 104, 90007, 3, 2)) // FuryExpersion
                .addCfgBytes(cfgBytes(RobotAiConfigManager.AI_TYPE_MATCH, 105, 90008, 3, 2)) // PutAltarMonster
                .build();


        aiCfg.loadRobotAICfgList(cfg);

        long playerGuid = 201L;
        long heroGuid = 2001L;
        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500);

        BehaviorTree tree = aiCfg.tryBuildBehaviorTreeForHero(hero);
        assertNotNull(tree, "包含常见 modelId 的配置树应可构建（不应回退为 null）");
    }

    private static ByteString cfgBytes(int aiType, int id, int modelId, int nodeType, int parentId, int... params) {
        SRobotAICfg cfg = new SRobotAICfg();
        cfg.aiType = aiType;
        cfg.id = id;
        cfg.modelID = modelId;
        cfg.nodeType = nodeType;
        cfg.parentID = parentId;
        for (int i = 0; i < cfg.parameters.length; i++) {
            cfg.parameters[i] = (params != null && i < params.length) ? params[i] : 0;
        }
        return ByteString.copyFrom(CODEC.encode(cfg));
    }
}
