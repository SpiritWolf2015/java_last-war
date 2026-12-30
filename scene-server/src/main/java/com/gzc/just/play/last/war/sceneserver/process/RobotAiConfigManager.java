package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.ai.robot.BattleAiNodeDeps;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAbsorbAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAbsorbingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConsts;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAttackingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotBeHurtedCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotBuyItemAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotCheckAttackTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotControlCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotCpBiggerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotDeadCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyHeroAttackFriendHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyHeroHPLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyTargetHpLowerThanHitCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFriendHeroHurtedCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFullFuryCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFuryExpersionAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotGameInStartTimeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasAbsorbMonsterCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasCpForAbsorbCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasCpToBuyItemCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasEmptyAbsorbSlotCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasEnemyHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasItemToBuyCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasSelfAltarCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHaveSkillByTypeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroInSpringCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroNumLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotIdleAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotInAttackRangeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotLevelBiggerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMonsterTypeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveByPathAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMovingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNoEnemyCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNoEnemyHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNotBeHurtCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNotSilenceCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPrepareSkillCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPutAltarMonsterAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotRandomCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotRestrainCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSelfHPLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillInDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillNotCdCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillOutDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillTypeCheckCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotTransHomeAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotTransHomeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUseSkillAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUsingSkillCondition;
import com.gzc.just.play.last.war.sceneserver.battle.system.BehaviorNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 机器人 AI 配置管理器。
 * <p>
 * 对齐 C++：CS 下发 `NotifyRobotAICfgList/NotifyRobotAIPathCfgList`，cfg[i] 为 msgpack payload
 * （由 {@link ConfigPayloadCodec} 编解码，布局由共享 POJO 承载，不再依赖 struct 字节 offset）：
 * - {@code SRobotAICfg}: (aiType,id,modelID,nodeType,parentID,parameters[16])
 * - {@code SRobotAIPathCfg}: (id,mapID,campID,pathID,x,y,z)
 * <p>
 * Java 侧优先用该配置构建 Hero 机器人行为树；若配置不完整/包含未支持节点，则回退到硬编码行为树。
 */
@Singleton
public final class RobotAiConfigManager implements ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotAiConfigManager.class);

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    ConfigPayloadCodec codec;

    @Inject
    public RobotAiConfigManager() {
    }

    /** 由图构造后由显式装配入口注入可选编解码器。 */
    /** 装配期注入配置载荷编解码器（dao 具名入口）。 */
    public void configureCodec(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    public RobotAiConfigManager(ConfigPayloadCodec codec) {
        this();
        this.codec = codec;
    }

    private Map<Integer, List<RobotAICfg>> cfgByAiType = new HashMap<>();

    private Map<Integer, Map<Integer, List<RobotAIPathCfg>>> pathByMapIdAndCamp = new HashMap<>();

    /**
     * 获取某张地图/阵营的路径点集合（对齐 C++ `CSSAI_HeroRobot::m_path`）。
     * <p>
     * 返回：paths[pathIndex][nodeIndex]。
     */
    public List<List<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position>> getPathVec(int mapId,
        int campId) {
        Map<Integer, List<RobotAIPathCfg>> byCamp = pathByMapIdAndCamp.get(mapId);
        if (byCamp == null) {
            return java.util.Collections.emptyList();
        }
        List<RobotAIPathCfg> rows = byCamp.get(campId);
        if (rows == null || rows.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        // 按 pathId 分组
        java.util.Map<Integer, java.util.List<RobotAIPathCfg>> byPath = new java.util.HashMap<>();
        for (RobotAIPathCfg r : rows) {
            if (r == null) {
                continue;
            }
            java.util.List<RobotAIPathCfg> bucket = byPath.get(r.pathId);
            if (bucket == null) {
                bucket = new java.util.ArrayList<>();
                byPath.put(r.pathId, bucket);
            }
            bucket.add(r);
        }

        java.util.ArrayList<Integer> pathIds = new java.util.ArrayList<>(byPath.keySet());
        java.util.Collections.sort(pathIds);

        java.util.ArrayList<java.util.List<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position>> out =
            new java.util.ArrayList<>();
        for (Integer pidObj : pathIds) {
            int pid = pidObj != null ? pidObj : 0;
            java.util.List<RobotAIPathCfg> list = byPath.get(pid);
            if (list == null || list.isEmpty()) {
                continue;
            }
            list.sort(new RobotAIPathCfgIdComparator());

            java.util.ArrayList<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position> path =
                new java.util.ArrayList<>();
            for (RobotAIPathCfg p : list) {
                if (p == null) {
                    continue;
                }
                path.add(new com.gzc.just.play.last.war.sceneserver.gameobject.base.Position(p.x, p.y, p.z));
            }
            if (!path.isEmpty()) {
                out.add(path);
            }
        }
        return out;
    }

    public void clear() {
        cfgByAiType = new HashMap<>();
        pathByMapIdAndCamp = new HashMap<>();
    }

    public void loadRobotAICfgList(CSToSS.NotifyRobotAICfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        Map<Integer, List<RobotAICfg>> local = new HashMap<>();

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SRobotAICfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SRobotAICfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[RobotAiConfig] failed to decode RobotAICfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            if (src == null) {
                bad++;
                continue;
            }
            RobotAICfg parsed = toRobotAiConfig(src);
            List<RobotAICfg> bucket = local.get(parsed.aiType);
            if (bucket == null) {
                bucket = new ArrayList<>();
                local.put(parsed.aiType, bucket);
            }
            bucket.add(parsed);
            ok++;
        }

        // 使用新配置整体替换旧快照（避免部分覆盖造成行为树构建不一致）。
        cfgByAiType = local;

        LOGGER.info("Load RobotAICfg: ok={} bad={} total={} aiTypes={}", ok, bad, msg.getCfgCount(),
            cfgByAiType.keySet());
    }

    public void loadRobotAIPathCfgList(CSToSS.NotifyRobotAIPathCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        Map<Integer, Map<Integer, List<RobotAIPathCfg>>> local = new HashMap<>();

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SRobotAIPathCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SRobotAIPathCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[RobotAiConfig] failed to decode RobotAIPathCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            if (src == null) {
                bad++;
                continue;
            }
            RobotAIPathCfg parsed = toRobotAiPathConfig(src);
            Map<Integer, List<RobotAIPathCfg>> campMap = local.get(parsed.mapId);
            if (campMap == null) {
                campMap = new HashMap<>();
                local.put(parsed.mapId, campMap);
            }
            List<RobotAIPathCfg> bucket = campMap.get(parsed.campId);
            if (bucket == null) {
                bucket = new ArrayList<>();
                campMap.put(parsed.campId, bucket);
            }
            bucket.add(parsed);
            ok++;
        }

        pathByMapIdAndCamp = local;

        LOGGER.info("Load RobotAIPathCfg: ok={} bad={} total={} mapIds={}", ok, bad, msg.getCfgCount(),
            pathByMapIdAndCamp.keySet());
    }

    /**
     * 尝试为 Hero 构建配置驱动行为树；若配置不可用/不完整返回 null。
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit, BattleAiNodeDeps deps) {
        return tryBuildBehaviorTreeForHero(heroUnit, RobotAiConsts.AI_TYPE_MATCH, deps);
    }

    /**
     * 尝试为 Hero 构建配置驱动行为树；若配置不可用/不完整返回 null。
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit, int aiType, BattleAiNodeDeps deps) {
        if (heroUnit == null) {
            return null;
        }

        List<RobotAICfg> cfgs = cfgByAiType.get(aiType);
        if (cfgs == null || cfgs.isEmpty()) {
            return null;
        }

        // 1) 找 root
        RobotAICfg rootCfg = null;
        for (RobotAICfg c : cfgs) {
            if (c == null || c.parentId != 0) {
                continue;
            }
            if (rootCfg == null || c.id < rootCfg.id) {
                rootCfg = c;
            }
        }
        if (rootCfg == null) {
            return null;
        }

        // 2) 先创建所有节点（要求全部可创建，否则回退硬编码）
        Map<Integer, BehaviorNode> idToNode = new HashMap<>();
        for (RobotAICfg c : cfgs) {
            if (c == null) {
                continue;
            }
            BehaviorNode node = createNodeFromCfg(c, deps);
            if (node == null) {
                LOGGER.warn("Robot BT cfg unsupported: aiType={} id={} parent={} nodeType={} modelId={}",
                    c.aiType, c.id, c.parentId, c.nodeType, c.modelId);
                return null;
            }
            idToNode.put(c.id, node);
        }

        BehaviorNode root = idToNode.get(rootCfg.id);
        if (root == null) {
            return null;
        }

        // 3) 建立父子关系（按 id 排序，保证树结构稳定）
        List<RobotAICfg> sortedCfgs = new ArrayList<>(cfgs);
        sortedCfgs.sort(new RobotAICfgIdComparator());
        for (RobotAICfg c : sortedCfgs) {
            if (c == null || c.parentId == 0) {
                continue;
            }
            BehaviorNode parent = idToNode.get(c.parentId);
            BehaviorNode child = idToNode.get(c.id);
            if (parent == null || child == null) {
                continue;
            }

            if (parent instanceof SelectorNode s) {
                s.addChild(child);
            } else if (parent instanceof SequenceNode s) {
                s.addChild(child);
            } else {
                // leaf 节点不应有子节点，忽略。
            }
        }

        BehaviorTree tree = new BehaviorTree("HeroRobotBT-Cfg", heroUnit, root);
        tree.initialize();
        return tree;
    }

    /** SRobotAICfg → RobotAICfg（字段名即契约，不再依赖 struct 字节 offset） */
    private RobotAICfg toRobotAiConfig(SRobotAICfg src) {
        RobotAICfg cfg = new RobotAICfg();
        cfg.aiType = src.aiType;
        cfg.id = src.id;
        cfg.modelId = src.modelID;
        cfg.nodeType = src.nodeType;
        cfg.parentId = src.parentID;
        // C++ n32Value 固定 16 槽位；payload 侧长度不足时按 0 补齐，保持原语义。
        cfg.params = new int[16];
        int[] srcParams = src.parameters;
        for (int i = 0; i < cfg.params.length; i++) {
            cfg.params[i] = (srcParams != null && i < srcParams.length) ? srcParams[i] : 0;
        }
        return cfg;
    }

    /** SRobotAIPathCfg → RobotAIPathCfg（字段名即契约，不再依赖 struct 字节 offset） */
    private RobotAIPathCfg toRobotAiPathConfig(SRobotAIPathCfg src) {
        RobotAIPathCfg cfg = new RobotAIPathCfg();
        cfg.id = src.id;
        cfg.mapId = src.mapID;
        cfg.campId = src.campID;
        cfg.pathId = src.pathID;
        cfg.x = src.x;
        cfg.y = src.y;
        cfg.z = src.z;
        return cfg;
    }

    private BehaviorNode createNodeFromCfg(RobotAICfg cfg, BattleAiNodeDeps deps) {
        if (cfg == null) {
            return null;
        }

        // 对齐 C++ EBTreeNodeType：
        // 0 selector（选择器）、1 sequence（序列）、2 condition（条件）、3 action（动作）
        var switchKey = cfg.nodeType;
        if (switchKey == 0) {
            return new SelectorNode("Selector#" + cfg.id);
        } else if (switchKey == 1) {
            return new SequenceNode("Sequence#" + cfg.id);
        } else if (switchKey == 2) {
            return createCondition(cfg, deps);
        } else if (switchKey == 3) {
            return createAction(cfg, deps);
        }
        return null;
    }

    private BehaviorNode createCondition(RobotAICfg cfg, BattleAiNodeDeps deps) {
        if (cfg == null) {
            return null;
        }

        int[] p = cfg.params;
        int p0 = (p != null && p.length > 0) ? p[0] : 0;
        int p1 = (p != null && p.length > 1) ? p[1] : 0;
        int p2 = (p != null && p.length > 2) ? p[2] : 0;

        var switchKey = cfg.modelId;
        if (switchKey == 80001) {
            return new RobotGameInStartTimeCondition("GameInStartTime", deps);
        } else if (switchKey == 80005) {
            return new RobotControlCondition("Control", deps);
        } else if (switchKey == 80006) {
            return new RobotDeadCondition("Dead");
        } else if (switchKey == 80007) {
            return new RobotMovingCondition("Moving", deps);
        } else if (switchKey == 80008) {
            return new RobotRestrainCondition("Restrain");
        } else if (switchKey == 80010) {
            return new RobotTransHomeCondition("TransHome", deps);
        } else if (switchKey == 80011) {
            return new RobotHeroNumLowerCondition("HeroNumLower", p0, deps);
        } else if (switchKey == 80012) {
            return new RobotSelfHPLowerCondition("SelfHPLower", p0);
        } else if (switchKey == 80014) {
            return new RobotHaveSkillByTypeCondition("HaveSkillByType", p, deps);
        } else if (switchKey == 80017) {
            return new RobotNotSilenceCondition("NotSilence");
                // 买装/吸附守门条件;
        } else if (switchKey == 80003) {
            return new RobotHasItemToBuyCondition("HasItemToBuy", deps);
        } else if (switchKey == 80004) {
            return new RobotHasCpToBuyItemCondition("HasCpToBuyItem", deps);
        } else if (switchKey == 80032) {
            return new RobotHasEmptyAbsorbSlotCondition("HasEmptyAbsorbSlot", deps);
                // 受击/攻击状态;
        } else if (switchKey == 80013) {
            return new RobotBeHurtedCondition("BeHurted", p0, p1, p2, deps);
        } else if (switchKey == 80009) {
            return new RobotAttackingCondition("Attacking", deps);
                // 关键技能决策链：PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist;
        } else if (switchKey == 80034) {
            return new RobotPrepareSkillCondition("PrepareSkill", deps);
        } else if (switchKey == 80015) {
            return new RobotSkillNotCdCondition("SkillNotCD", deps);
        } else if (switchKey == 80016) {
            return new com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition("SkillHasCost", deps);
        } else if (switchKey == 80018) {
            return (p0 == 1)
                ? new RobotInAttackRangeCondition("InAttackRange", deps)
                : new RobotSkillInDistCondition("SkillInDist", deps);
        } else if (switchKey == 80022) {
            return new RobotSkillOutDistCondition("SkillOutDist", p0, deps);
                // 目标相关;
        } else if (switchKey == 80023) {
            return new RobotHasEnemyHeroCondition("HasEnemyHero", p0, deps);
        } else if (switchKey == 80025) {
            return new RobotHasTargetCondition("HasTarget", p0, p1, deps);
        } else if (switchKey == 80024) {
            return new RobotEnemyHeroHPLowerCondition("EnemyHeroHPLower", p0, deps);
        } else if (switchKey == 80019) {
            return new RobotNoEnemyHeroCondition("NoEnemyHero", p0, deps);
        } else if (switchKey == 80020) {
            return new RobotFriendHeroHurtedCondition("FriendHeroHurted", p0, deps);
        } else if (switchKey == 80021) {
            return new RobotEnemyHeroAttackFriendHeroCondition("EnemyHeroAttackFriendHero", p0, deps);
        } else if (switchKey == 80026) {
            return new RobotNoEnemyCondition("NoEnemy", p0, deps);
        } else if (switchKey == 80027) {
            return new RobotHasAbsorbMonsterCondition("HasAbsorbMonster", deps);
        } else if (switchKey == 80028) {
            return new RobotHasSelfAltarCondition("HasSelfAltar", p0, p1, deps);
        } else if (switchKey == 80029) {
            return new RobotRandomCondition("Random", p0, deps);
        } else if (switchKey == 80030) {
            return new RobotLevelBiggerCondition("LevelBigger", p0);
        } else if (switchKey == 80031) {
            return new RobotCpBiggerCondition("CpBigger", p0);
        } else if (switchKey == 80033) {
            return new RobotAbsorbingCondition("Absorbing", deps);
        } else if (switchKey == 80035) {
            return new RobotFullFuryCondition("FullFury", deps);
        } else if (switchKey == 80036) {
            return new RobotEnemyTargetHpLowerThanHitCondition("EnemyTargetHpLowerThanHit", deps);
        } else if (switchKey == 80039) {
            return new RobotHeroInSpringCondition("HeroInSpring", deps);
        } else if (switchKey == 80040) {
            return new RobotNotBeHurtCondition("NotBeHurt", p0, p1, deps);
        } else if (switchKey == 80041) {
            return new RobotSkillTypeCheckCondition("SkillTypeCheck", p0, deps);
        } else if (switchKey == 80042) {
            return new RobotMonsterTypeCondition("MonsterType", p0, deps);
        } else if (switchKey == 80043) {
            return new RobotCheckAttackTargetCondition("CheckAttackTarget", deps);
        } else if (switchKey == 80044) {
            return new RobotHasCpForAbsorbCondition("HasCpForAbsorb", deps);
                // 行为阶段（近似）;
        } else if (switchKey == 80037) {
            return new RobotAutoAttackingCondition("AutoAttacking", deps);
        } else if (switchKey == 80038) {
            return new RobotUsingSkillCondition("UsingSkill", deps);
        }
        return null;

    }

    private BehaviorNode createAction(RobotAICfg cfg, BattleAiNodeDeps deps) {
        if (cfg == null) {
            return null;
        }

        int[] p = cfg.params;
        int p0 = (p != null && p.length > 0) ? p[0] : 0;

        var switchKey = cfg.modelId;
        if (switchKey == 90003) {
            return new RobotUseSkillAction("UseSkill", p0, deps);
        } else if (switchKey == 90006) {
            return new RobotAutoAttackAction("NormalAttack", deps);
                // 对齐 C++ `CSSBTreeAct_BuyItem`;
        } else if (switchKey == 90002) {
            return new RobotBuyItemAction("BuyItem", deps);
                // 对齐 C++ `CSSBTreeAct_Absorb`;
        } else if (switchKey == 90009) {
            return new RobotAbsorbAction("Absorb", deps);
                // 对齐 C++ `CSSBTreeAct_FuryExpersion`;
        } else if (switchKey == 90007) {
            return new RobotFuryExpersionAction("FuryExpersion", deps);
                // 对齐 C++ `CSSBTreeAct_PutAltarMonster`;
        } else if (switchKey == 90008) {
            return new RobotPutAltarMonsterAction("PutAltarMonster", deps);
                // 对齐 C++ `CSSBTreeAct_MoveByPath`;
        } else if (switchKey == 90005) {
            return new RobotMoveByPathAction("MoveByPath", p0, deps);
                // 对齐 C++ `CSSBTreeAct_TransHome`：固定使用脚本回城技能常量 `c_transHomeSkillID`。;
        } else if (switchKey == 90004) {
            return new RobotTransHomeAction("TransHome", deps);
                // 对齐 C++ `CSSBTreeAct_Wait`;
        } else if (switchKey == 90001) {
            return new RobotIdleAction("Idle");
        }
        return null;

    }

}
