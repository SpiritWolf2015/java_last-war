package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;



/**
 * 瀵归綈 C++ `PrepareSkill`锛氬噯澶囨湰甯у€欓€夋妧鑳借〃銆?
 * <p>
 * C++ 璇箟锛氬悓甯у悎骞惰嫳闆勫綋鍓嶅彲鐢ㄧ殑澶氭潵婧愭妧鑳藉€欓€夛紙杩愯鏃舵妧鑳?/ HeroCfg / 鐗╁搧 / 鍚搁檮锛夛紝
 * 鍐嶄氦缁欏悗缁妭鐐瑰仛 CD/璺濈杩囨护銆?
 */
public class RobotPrepareSkillCondition extends ConditionNode {

    private static final long PREPARE_REFRESH_MS = 800;
    /** 瀵归綈 C++ `SSAI_HeroRobot::c_transHomeSkillID`锛氳剼鏈寲鍥炲煄鎶€鑳戒笉杩涘叆閫氱敤 PrepareSkill 鍊欓€夈€?*/
    private static final int TRANS_HOME_SKILL_ID = 100001;


    public RobotPrepareSkillCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        // 鑺傛祦锛氶伩鍏嶆瘡 tick 鍙嶅鏋勫缓锛堝榻?C++锛歱repare 鍒楄〃閫氬父鎸夊績璺宠妭濂忔洿鏂帮級
        if (now - mem.getLastPrepareAtMillis() < PREPARE_REFRESH_MS && !mem.getCandidates().isEmpty()) {
            return Result.SUCCESS;
        }

        SkillManager sm = session.getSkillManager(unit.getObjectId());
        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();
        LinkedHashMap<Integer, SkillConfig> candidateBySkillId = new LinkedHashMap<>();

        // ===== self/no-target 琛ラ綈锛氭斁寮€鍊欓€夐泦鐨勭洰鏍囩被鍨嬭繃婊?=====
        // 璇存槑锛?
        // - C++ 鐨?UseSkill(parameters[0]) 鏀寔瀵硅嚜宸?鏃犳潯浠堕噴鏀俱€?
        // - Java 涔嬪墠涓洪伩鍏嶉摼璺笉瀹屾暣锛屽己鍒跺彧淇濈暀 canTargetEnemy銆?
        // - 鐜板湪 SkillInDist/UseSkill 宸茶ˉ榻?self/no-target 鐨勬渶灏忛摼璺紝鍥犳杩欓噷鏀惧紑杩囨护锛氬厑璁?enemy/ally/self/no-target銆?


        // 閫夋嫨鍋忓ソ锛氭牴鎹綋鍓?lockedTarget 鐨勯樀钀ュ叧绯诲仛寮辨帓搴忓亸濂斤紝閬垮厤鈥滄棤鎰忎箟鍊欓€夆€濇姠鍗犱紭鍏堢骇銆?
        final Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        final Long locked = (playerGuid != null && playerGuid > 0) ? session.getLockedTarget(playerGuid) : null;
        final GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;

        final boolean hasTarget;
        final long lockedObjGuid;
        final com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp lockedCamp;
        if (lockedUnit != null && !lockedUnit.isDead()) {
            hasTarget = true;
            lockedObjGuid = lockedUnit.getObjectId();
            lockedCamp = lockedUnit.getCamp();
        } else {
            hasTarget = false;
            lockedObjGuid = 0L;
            lockedCamp = null;
        }

        final boolean targetIsSelf = hasTarget && lockedObjGuid == unit.getObjectId();
        final boolean targetIsEnemy = hasTarget
                && com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.isEnemy(unit.getCamp(), lockedCamp);




        // 0) 杩愯鏃舵妧鑳斤細浼樺厛绾冲叆 SkillManager 宸插姞杞芥妧鑳斤紙瀵归綈 Java battle 杩愯鎬佸彛寰勶級
        if (sm != null) {
            for (Skill s : sm.getAllSkills()) {
                addCandidate(candidateBySkillId, s != null ? s.getConfig() : null);
            }
        }

        if (unit instanceof Hero hero) {
            // 1) 鐗╁搧鎶€鑳斤細鏉ヨ嚜 Hero 杩愯鏃剁墿鍝佹牸锛坧os->skillId + count锛?
            for (int pos = 0; pos < hero.getGoodsSlotSize(); pos++) {
                int sid = hero.getGoodsSkillIdAt(pos);
                int cnt = hero.getGoodsCountAt(pos);
                if (sid <= 0 || cnt <= 0) {
                    continue;
                }
                addCandidate(candidateBySkillId, cfgMgr.getSkillConfig(sid));
            }

            // 2) 鑻遍泟鎶€鑳斤細鎸?HeroCfg 鐨?skillList 妲戒綅閫夊彇锛堝榻?C++ fury 妲戒綅杩囨护锛?
            int[] heroSkills = UnitConfigManager.getInstance().getHeroSkillList(hero.getHeroTypeId());
            boolean fury = hero.isFuryRunState();
            if (heroSkills != null && heroSkills.length > 0) {
                for (int i = 0; i < heroSkills.length && i <= 3; i++) {
                    boolean pick = (!fury && i <= 1) || (fury && i >= 2 && i <= 3);
                    if (!pick) {
                        continue;
                    }
                    int sid = heroSkills[i];
                    if (sid <= 0) {
                        continue;
                    }
                    addCandidate(candidateBySkillId, cfgMgr.getSkillConfig(sid));
                }
            }

            // 3) 鍚搁檮鎶€鑳斤細鏉ヨ嚜 Hero 鍚搁檮妲借繍琛屾椂锛坰lot->skillId + monsterTypeId锛?
            for (int slot = 0; slot < 2; slot++) {
                int monsterTypeId = hero.getAbsorbMonsterTypeId(slot);
                int sid = hero.getAbsorbSkillId(slot);
                if (monsterTypeId <= 0 || sid <= 0) {
                    continue;
                }
                addCandidate(candidateBySkillId, cfgMgr.getSkillConfig(sid));
            }
        }

        ArrayList<SkillConfig> tmp = new ArrayList<>(candidateBySkillId.values());



        // 鎺掑簭绛栫暐锛?
        // 1) 浼樺厛鈥滄洿鍖归厤褰撳墠閿佸畾鐩爣璇箟鈥濈殑鎶€鑳斤紙鏁屾柟閿佸畾浼樺厛 enemy锛涙棤閿佸畾浼樺厛 no-target/self锛?
        // 2) 鏇寸煭 CD 浼樺厛
        // 3) 鍚?CD锛氭洿杩滄柦娉曡窛绂讳紭鍏?
        // 4) 鏈€鍚庢寜 skillId 绋冲畾
        tmp.sort(Comparator
                .comparingInt((SkillConfig c) -> {
                    if (!hasTarget) {
                        if (!c.isRequiresTarget()) {
                            return 0;
                        }
                        if (c.isCanTargetSelf()) {
                            return 1;
                        }
                        return 2;
                    }
                    if (targetIsSelf) {
                        return c.isCanTargetSelf() ? 0 : 1;
                    }
                    if (targetIsEnemy) {
                        if (c.isCanTargetEnemy()) {
                            return 0;
                        }
                        if (!c.isRequiresTarget()) {
                            return 1;
                        }
                        return 2;
                    }
                    // 闈炴晫鏂癸紙鍙嬫柟/涓珛锛夛細浼樺厛 ally/self
                    if (c.isCanTargetAlly() || c.isCanTargetSelf()) {
                        return 0;
                    }
                    if (!c.isRequiresTarget()) {
                        return 1;
                    }
                    return 2;
                })
                .thenComparingInt(SkillConfig::getCooldownTime)
                .thenComparing(Comparator.comparingDouble((SkillConfig c) -> c.getCastRange()).reversed())
                .thenComparingInt(SkillConfig::getSkillId));


        ArrayList<Integer> ids = new ArrayList<>();
        for (SkillConfig cfg : tmp) {
            ids.add(cfg.getSkillId());
        }

        mem.setCandidates(ids, now);
        mem.clearSelected();

        return ids.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }

    private static void addCandidate(LinkedHashMap<Integer, SkillConfig> candidateBySkillId, SkillConfig cfg) {
        if (candidateBySkillId == null || cfg == null || cfg.getSkillId() <= 0) {
            return;
        }
        if (isScriptExcludedSkill(cfg.getSkillId())) {
            return;
        }
        if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
            return;
        }
        candidateBySkillId.putIfAbsent(cfg.getSkillId(), cfg);
    }

    private static boolean isScriptExcludedSkill(int skillId) {
        return skillId == TRANS_HOME_SKILL_ID;
    }
}




