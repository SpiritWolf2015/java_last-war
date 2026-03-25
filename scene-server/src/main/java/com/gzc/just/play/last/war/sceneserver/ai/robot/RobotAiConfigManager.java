package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorNode;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.google.protobuf.ByteString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 机器人 AI 配置管理器。
 * <p>
 * 对齐 C++：CS 下发 `NotifyRobotAICfgList/NotifyRobotAIPathCfgList`，cfg[i] 为二进制 struct：
 * - {@code SRobotAICfg}: (aiType,id,modelId,nodeType,parentId,params[16])
 * - {@code SRobotAIPathCfg}: (id,mapId,campId,pathId,x,y,z)
 * <p>
 * Java 侧优先用该配置构建 Hero 机器人行为树；若配置不完整/包含未支持节点，则回退到硬编码行为树。
 */
public final class RobotAiConfigManager {

    private static final Logger log = LoggerFactory.getLogger(RobotAiConfigManager.class);

    /** 对齐 C++ `ERobotAIType::eRobotAIType_Match`。 */
    public static final int AI_TYPE_MATCH = 2;

    private static volatile RobotAiConfigManager instance;

    public static RobotAiConfigManager getInstance() {
        if (instance == null) {
            synchronized (RobotAiConfigManager.class) {
                if (instance == null) {
                    instance = new RobotAiConfigManager();
                }
            }
        }
        return instance;
    }

    private RobotAiConfigManager() {
    }

    private final Map<Integer, List<RobotAICfg>> cfgByAiType = new ConcurrentHashMap<>();

    private final Map<Integer, Map<Integer, List<RobotAIPathCfg>>> pathByMapIdAndCamp = new ConcurrentHashMap<>();

    /**
     * 获取某张地图/阵营的路径点集合（对齐 C++ `CSSAI_HeroRobot::m_path`）。
     * <p>
     * 返回：paths[pathIndex][nodeIndex]。
     */
    public List<List<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position>> getPathVec(int mapId, int campId) {
        Map<Integer, List<RobotAIPathCfg>> byCamp = pathByMapIdAndCamp.get(mapId);
        if (byCamp == null) {
            return java.util.Collections.emptyList();
        }
        List<RobotAIPathCfg> rows = byCamp.get(campId);
        if (rows == null || rows.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        // group by pathId
        java.util.Map<Integer, java.util.List<RobotAIPathCfg>> byPath = new java.util.HashMap<>();
        for (RobotAIPathCfg r : rows) {
            if (r == null) {
                continue;
            }
            byPath.computeIfAbsent(r.pathId, k -> new java.util.ArrayList<>()).add(r);
        }

        java.util.ArrayList<Integer> pathIds = new java.util.ArrayList<>(byPath.keySet());
        java.util.Collections.sort(pathIds);

        java.util.ArrayList<java.util.List<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position>> out = new java.util.ArrayList<>();
        for (Integer pidObj : pathIds) {
            int pid = pidObj != null ? pidObj : 0;
            java.util.List<RobotAIPathCfg> list = byPath.get(pid);
            if (list == null || list.isEmpty()) {
                continue;
            }
            list.sort(java.util.Comparator.comparingInt(a -> a != null ? a.id : 0));

            java.util.ArrayList<com.gzc.just.play.last.war.sceneserver.gameobject.base.Position> path = new java.util.ArrayList<>();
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
        cfgByAiType.clear();
        pathByMapIdAndCamp.clear();
    }

    public void loadRobotAICfgList(CSToSS.NotifyRobotAICfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        Map<Integer, List<RobotAICfg>> local = new HashMap<>();

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            RobotAICfg parsed = parseRobotAICfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            local.computeIfAbsent(parsed.aiType, k -> new ArrayList<>()).add(parsed);
            ok++;
        }

        // 使用新配置替换旧配置（避免部分覆盖造成行为树构建不一致）。
        cfgByAiType.clear();
        cfgByAiType.putAll(local);

        log.info("Load RobotAICfg: ok={} bad={} total={} aiTypes={}", ok, bad, msg.getCfgCount(), cfgByAiType.keySet());
    }

    public void loadRobotAIPathCfgList(CSToSS.NotifyRobotAIPathCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        Map<Integer, Map<Integer, List<RobotAIPathCfg>>> local = new HashMap<>();

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            RobotAIPathCfg parsed = parseRobotAIPathCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            local
                    .computeIfAbsent(parsed.mapId, k -> new HashMap<>())
                    .computeIfAbsent(parsed.campId, k -> new ArrayList<>())
                    .add(parsed);
            ok++;
        }

        pathByMapIdAndCamp.clear();
        pathByMapIdAndCamp.putAll(local);

        log.info("Load RobotAIPathCfg: ok={} bad={} total={} mapIds={}", ok, bad, msg.getCfgCount(), pathByMapIdAndCamp.keySet());
    }

    /**
     * 尝试为 Hero 构建配置驱动行为树；若配置不可用/不完整返回 null。
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit) {
        return tryBuildBehaviorTreeForHero(heroUnit, AI_TYPE_MATCH);
    }

    /**
     * 尝试为 Hero 构建配置驱动行为树；若配置不可用/不完整返回 null。
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit, int aiType) {
        if (heroUnit == null) {
            return null;
        }

        List<RobotAICfg> cfgs = cfgByAiType.get(aiType);
        if (cfgs == null || cfgs.isEmpty()) {
            return null;
        }

        // 1) 找 root
        RobotAICfg rootCfg = cfgs.stream()
                .filter(c -> c != null && c.parentId == 0)
                .min(Comparator.comparingInt(c -> c.id))
                .orElse(null);
        if (rootCfg == null) {
            return null;
        }

        // 2) 先创建所有节点（要求全部可创建，否则回退硬编码）
        Map<Integer, BehaviorNode> idToNode = new HashMap<>();
        for (RobotAICfg c : cfgs) {
            if (c == null) {
                continue;
            }
            BehaviorNode node = createNodeFromCfg(c);
            if (node == null) {
                log.warn("Robot BT cfg unsupported: aiType={} id={} parent={} nodeType={} modelId={}",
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
        cfgs.stream()
                .filter(c -> c != null)
                .sorted(Comparator.comparingInt(c -> c.id))
                .forEach(c -> {
                    if (c.parentId == 0) {
                        return;
                    }
                    BehaviorNode parent = idToNode.get(c.parentId);
                    BehaviorNode child = idToNode.get(c.id);
                    if (parent == null || child == null) {
                        return;
                    }

                    if (parent instanceof SelectorNode s) {
                        s.addChild(child);
                    } else if (parent instanceof SequenceNode s) {
                        s.addChild(child);
                    } else {
                        // leaf 节点不应有子节点，忽略。
                    }
                });

        BehaviorTree tree = new BehaviorTree("HeroRobotBT-Cfg", heroUnit, root);
        tree.initialize();
        return tree;
    }

    private static RobotAICfg parseRobotAICfg(ByteString raw) {
        if (raw == null) {
            return null;
        }
        byte[] bytes = raw.toByteArray();
        // C++ struct: 5 * int32 + 16 * int32 = 84 bytes（不含额外 padding）。
        if (bytes.length < 84) {
            return null;
        }

        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        RobotAICfg cfg = new RobotAICfg();
        cfg.aiType = bb.getInt();
        cfg.id = bb.getInt();
        cfg.modelId = bb.getInt();
        cfg.nodeType = bb.getInt();
        cfg.parentId = bb.getInt();
        cfg.params = new int[16];
        for (int i = 0; i < 16; i++) {
            cfg.params[i] = bb.getInt();
        }
        return cfg;
    }

    private static RobotAIPathCfg parseRobotAIPathCfg(ByteString raw) {
        if (raw == null) {
            return null;
        }
        byte[] bytes = raw.toByteArray();
        // C++ struct: 4 * int32 + 3 * float32 = 28 bytes。
        if (bytes.length < 28) {
            return null;
        }

        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        RobotAIPathCfg cfg = new RobotAIPathCfg();
        cfg.id = bb.getInt();
        cfg.mapId = bb.getInt();
        cfg.campId = bb.getInt();
        cfg.pathId = bb.getInt();
        cfg.x = bb.getFloat();
        cfg.y = bb.getFloat();
        cfg.z = bb.getFloat();
        return cfg;
    }

    private static BehaviorNode createNodeFromCfg(RobotAICfg cfg) {
        if (cfg == null) {
            return null;
        }

        // 对齐 C++ EBTreeNodeType:
        // 0 selector, 1 sequence, 2 condition, 3 action
        return switch (cfg.nodeType) {
            case 0 -> new SelectorNode("Selector#" + cfg.id);
            case 1 -> new SequenceNode("Sequence#" + cfg.id);
            case 2 -> createCondition(cfg);
            case 3 -> createAction(cfg);
            default -> null;
        };
    }

    private static BehaviorNode createCondition(RobotAICfg cfg) {
        if (cfg == null) {
            return null;
        }

        int[] p = cfg.params;
        int p0 = (p != null && p.length > 0) ? p[0] : 0;
        int p1 = (p != null && p.length > 1) ? p[1] : 0;
        int p2 = (p != null && p.length > 2) ? p[2] : 0;

        return switch (cfg.modelId) {
            // ===== 常用条件（对齐 C++ SSAI_HeroRobot::CreateCondition） =====
            case 80001 -> new RobotGameInStartTimeCondition("GameInStartTime");
            case 80005 -> new RobotControlCondition("Control");
            case 80006 -> new RobotDeadCondition("Dead");
            case 80007 -> new RobotMovingCondition("Moving");
            case 80008 -> new RobotRestrainCondition("Restrain");

            case 80010 -> new RobotTransHomeCondition("TransHome", p0);
            case 80011 -> new RobotHeroNumLowerCondition("HeroNumLower", p0);
            case 80012 -> new RobotSelfHPLowerCondition("SelfHPLower", p0);
            case 80014 -> new RobotHaveSkillByTypeCondition("HaveSkillByType", p);
            case 80017 -> new RobotNotSilenceCondition("NotSilence");


            // 买装/吸附守门条件
            case 80003 -> new RobotHasItemToBuyCondition("HasItemToBuy");
            case 80004 -> new RobotHasCpToBuyItemCondition("HasCpToBuyItem");
            case 80032 -> new RobotHasEmptyAbsorbSlotCondition("HasEmptyAbsorbSlot");


            // 受击/攻击状态
            case 80013 -> new RobotBeHurtedCondition("BeHurted", p0, p1, p2);
            case 80009 -> new RobotAttackingCondition("Attacking");

            // 关键技能决策链：PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist
            case 80034 -> new RobotPrepareSkillCondition("PrepareSkill");
            case 80015 -> new RobotSkillNotCdCondition("SkillNotCD");
            case 80016 -> new com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition("SkillHasCost");

            case 80018 -> (p0 == 1)


                    ? new RobotInAttackRangeCondition("InAttackRange")
                    : new RobotSkillInDistCondition("SkillInDist");
            case 80022 -> new RobotSkillOutDistCondition("SkillOutDist", p0);

            // 目标相关
            case 80023 -> new RobotHasEnemyHeroCondition("HasEnemyHero", p0);
            case 80025 -> new RobotHasTargetCondition("HasTarget", p0, p1);
            case 80024 -> new RobotEnemyHeroHPLowerCondition("EnemyHeroHPLower", p0);
            case 80019 -> new RobotNoEnemyHeroCondition("NoEnemyHero", p0);
            case 80020 -> new RobotFriendHeroHurtedCondition("FriendHeroHurted", p0);
            case 80021 -> new RobotEnemyHeroAttackFriendHeroCondition("EnemyHeroAttackFriendHero", p0);
            case 80026 -> new RobotNoEnemyCondition("NoEnemy", p0);

            case 80027 -> new RobotHasAbsorbMonsterCondition("HasAbsorbMonster");
            case 80028 -> new RobotHasSelfAltarCondition("HasSelfAltar", p0, p1);
            case 80029 -> new RobotRandomCondition("Random", p0);
            case 80030 -> new RobotLevelBiggerCondition("LevelBigger", p0);
            case 80031 -> new RobotCpBiggerCondition("CpBigger", p0);
            case 80033 -> new RobotAbsorbingCondition("Absorbing");
            case 80035 -> new RobotFullFuryCondition("FullFury");
            case 80036 -> new RobotEnemyTargetHpLowerThanHitCondition("EnemyTargetHpLowerThanHit");
            case 80039 -> new RobotHeroInSpringCondition("HeroInSpring");
            case 80040 -> new RobotNotBeHurtCondition("NotBeHurt", p0, p1);
            case 80041 -> new RobotSkillTypeCheckCondition("SkillTypeCheck", p0);
            case 80042 -> new RobotMonsterTypeCondition("MonsterType", p0);
            case 80043 -> new RobotCheckAttackTargetCondition("CheckAttackTarget");
            case 80044 -> new RobotHasCpForAbsorbCondition("HasCpForAbsorb");



            // 行为阶段（近似）



            case 80037 -> new RobotAutoAttackingCondition("AutoAttacking");
            case 80038 -> new RobotUsingSkillCondition("UsingSkill");

            default -> null;
        };

    }

    private static BehaviorNode createAction(RobotAICfg cfg) {
        if (cfg == null) {
            return null;
        }

        int[] p = cfg.params;
        int p0 = (p != null && p.length > 0) ? p[0] : 0;

        return switch (cfg.modelId) {
            case 90003 -> new RobotUseSkillAction("UseSkill", p0);
            case 90006 -> new RobotAutoAttackAction("NormalAttack");
            // 对齐 C++ `CSSBTreeAct_BuyItem`
            case 90002 -> new RobotBuyItemAction("BuyItem");
            // 对齐 C++ `CSSBTreeAct_Absorb`
            case 90009 -> new RobotAbsorbAction("Absorb");
            // 对齐 C++ `CSSBTreeAct_FuryExpersion`
            case 90007 -> new RobotFuryExpersionAction("FuryExpersion");
            // 对齐 C++ `CSSBTreeAct_PutAltarMonster`
            case 90008 -> new RobotPutAltarMonsterAction("PutAltarMonster");
            // 对齐 C++ `CSSBTreeAct_MoveByPath`
            case 90005 -> new RobotMoveByPathAction("MoveByPath", p0);
            // 对齐 C++ `CSSBTreeAct_TransHome`：优先使用参数传入 skillId（部分配置会把技能号放在 parameters[0]）
            case 90004 -> new RobotTransHomeAction("TransHome", p0);
            // 对齐 C++ `CSSBTreeAct_Wait`
            case 90001 -> new RobotIdleAction("Idle");

            default -> null;
        };

    }


    static final class RobotAICfg {
        int aiType;
        int id;
        int modelId;
        int nodeType;
        int parentId;
        int[] params;
    }

    static final class RobotAIPathCfg {
        int id;
        int mapId;
        int campId;
        int pathId;
        float x;
        float y;
        float z;
    }
}
