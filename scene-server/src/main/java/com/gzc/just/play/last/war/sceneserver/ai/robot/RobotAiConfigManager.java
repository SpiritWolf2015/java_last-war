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
 * 鏈哄櫒浜?AI 閰嶇疆绠＄悊鍣ㄣ€?
 * <p>
 * 瀵归綈 C++锛欳S 涓嬪彂 `NotifyRobotAICfgList/NotifyRobotAIPathCfgList`锛宑fg[i] 涓轰簩杩涘埗 struct锛?
 * - {@code SRobotAICfg}: (aiType,id,modelId,nodeType,parentId,params[16])
 * - {@code SRobotAIPathCfg}: (id,mapId,campId,pathId,x,y,z)
 * <p>
 * Java 渚т紭鍏堢敤璇ラ厤缃瀯寤?Hero 鏈哄櫒浜鸿涓烘爲锛涜嫢閰嶇疆涓嶅畬鏁?鍖呭惈鏈敮鎸佽妭鐐癸紝鍒欏洖閫€鍒扮‖缂栫爜琛屼负鏍戙€?
 */
public final class RobotAiConfigManager {

    private static final Logger log = LoggerFactory.getLogger(RobotAiConfigManager.class);

    /** 瀵归綈 C++ `ERobotAIType::eRobotAIType_Match`銆?*/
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
     * 鑾峰彇鏌愬紶鍦板浘/闃佃惀鐨勮矾寰勭偣闆嗗悎锛堝榻?C++ `CSSAI_HeroRobot::m_path`锛夈€?
     * <p>
     * 杩斿洖锛歱aths[pathIndex][nodeIndex]銆?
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

        // 浣跨敤鏂伴厤缃浛鎹㈡棫閰嶇疆锛堥伩鍏嶉儴鍒嗚鐩栭€犳垚琛屼负鏍戞瀯寤轰笉涓€鑷达級銆?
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
     * 灏濊瘯涓?Hero 鏋勫缓閰嶇疆椹卞姩琛屼负鏍戯紱鑻ラ厤缃笉鍙敤/涓嶅畬鏁磋繑鍥?null銆?
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit) {
        return tryBuildBehaviorTreeForHero(heroUnit, AI_TYPE_MATCH);
    }

    /**
     * 灏濊瘯涓?Hero 鏋勫缓閰嶇疆椹卞姩琛屼负鏍戯紱鑻ラ厤缃笉鍙敤/涓嶅畬鏁磋繑鍥?null銆?
     */
    public BehaviorTree tryBuildBehaviorTreeForHero(GameUnit heroUnit, int aiType) {
        if (heroUnit == null) {
            return null;
        }

        List<RobotAICfg> cfgs = cfgByAiType.get(aiType);
        if (cfgs == null || cfgs.isEmpty()) {
            return null;
        }

        // 1) 鎵?root
        RobotAICfg rootCfg = cfgs.stream()
                .filter(c -> c != null && c.parentId == 0)
                .min(Comparator.comparingInt(c -> c.id))
                .orElse(null);
        if (rootCfg == null) {
            return null;
        }

        // 2) 鍏堝垱寤烘墍鏈夎妭鐐癸紙瑕佹眰鍏ㄩ儴鍙垱寤猴紝鍚﹀垯鍥為€€纭紪鐮侊級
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

        // 3) 寤虹珛鐖跺瓙鍏崇郴锛堟寜 id 鎺掑簭锛屼繚璇佹爲缁撴瀯绋冲畾锛?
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
                        // leaf 鑺傜偣涓嶅簲鏈夊瓙鑺傜偣锛屽拷鐣ャ€?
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
        // C++ struct: 5 * int32 + 16 * int32 = 84 bytes锛堜笉鍚澶?padding锛夈€?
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
        // C++ struct: 4 * int32 + 3 * float32 = 28 bytes銆?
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

        // 瀵归綈 C++ EBTreeNodeType:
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
            // ===== 甯哥敤鏉′欢锛堝榻?C++ SSAI_HeroRobot::CreateCondition锛?=====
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


            // 涔拌/鍚搁檮瀹堥棬鏉′欢
            case 80003 -> new RobotHasItemToBuyCondition("HasItemToBuy");
            case 80004 -> new RobotHasCpToBuyItemCondition("HasCpToBuyItem");
            case 80032 -> new RobotHasEmptyAbsorbSlotCondition("HasEmptyAbsorbSlot");


            // 鍙楀嚮/鏀诲嚮鐘舵€?
            case 80013 -> new RobotBeHurtedCondition("BeHurted", p0, p1, p2);
            case 80009 -> new RobotAttackingCondition("Attacking");

            // 鍏抽敭鎶€鑳藉喅绛栭摼锛歅repareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist
            case 80034 -> new RobotPrepareSkillCondition("PrepareSkill");
            case 80015 -> new RobotSkillNotCdCondition("SkillNotCD");
            case 80016 -> new com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition("SkillHasCost");

            case 80018 -> (p0 == 1)


                    ? new RobotInAttackRangeCondition("InAttackRange")
                    : new RobotSkillInDistCondition("SkillInDist");
            case 80022 -> new RobotSkillOutDistCondition("SkillOutDist", p0);

            // 鐩爣鐩稿叧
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



            // 琛屼负闃舵锛堣繎浼硷級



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
            // 瀵归綈 C++ `CSSBTreeAct_BuyItem`
            case 90002 -> new RobotBuyItemAction("BuyItem");
            // 瀵归綈 C++ `CSSBTreeAct_Absorb`
            case 90009 -> new RobotAbsorbAction("Absorb");
            // 瀵归綈 C++ `CSSBTreeAct_FuryExpersion`
            case 90007 -> new RobotFuryExpersionAction("FuryExpersion");
            // 瀵归綈 C++ `CSSBTreeAct_PutAltarMonster`
            case 90008 -> new RobotPutAltarMonsterAction("PutAltarMonster");
            // 瀵归綈 C++ `CSSBTreeAct_MoveByPath`
            case 90005 -> new RobotMoveByPathAction("MoveByPath", p0);
            // 瀵归綈 C++ `CSSBTreeAct_TransHome`锛氫紭鍏堜娇鐢ㄥ弬鏁颁紶鍏?skillId锛堥儴鍒嗛厤缃細鎶婃妧鑳藉彿鏀惧湪 parameters[0]锛?
            case 90004 -> new RobotTransHomeAction("TransHome", p0);
            // 瀵归綈 C++ `CSSBTreeAct_Wait`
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
