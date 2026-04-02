package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;


/**
 * 瀵归綈 C++ `SSBTreeAct_UseSkill(90003)`锛氭牴鎹?PrepareSkill 閫夋嫨鐨勬妧鑳藉彂璧疯緭鍏?Ask銆?
 * <p>
 * C++ 璇箟锛?
 * - parameters[0]=1锛氫复鏃舵妸閿佸畾鐩爣鏀规垚鑷繁锛堝鑷繁鏂芥硶/鍥炲煄绛夛級
 * - parameters[0]=2锛氳姹傞攣瀹氱洰鏍囦负鏁屾柟
 * - parameters[0]=3锛氳姹傞攣瀹氱洰鏍囦负鍙嬫柟锛?闈炴晫鏂?锛?
 * - parameters[0]=4锛氫笉鏍￠獙鐩爣璇箟
 * <p>
 * 涓斿綋鎶€鑳芥潵鑷墿鍝佹Ы鏃讹細鏀硅蛋 `AskUseGoods(goodspos)`銆?
 */
public class RobotUseSkillAction extends ActionNode {

    private static final long USE_SKILL_COOLDOWN_MS = 450;

    /** 瀵归綈 C++ `m_parameters[0]`锛氱洰鏍囪涔夈€?*/
    private final int targetMode;

    private long lastUseAt = 0;

    public RobotUseSkillAction(String name) {
        this(name, 2);
    }

    public RobotUseSkillAction(String name, int targetMode) {
        super(name);
        this.targetMode = targetMode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        int skillId = mem.getSelectedSkillId();
        if (skillId <= 0) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastUseAt < USE_SKILL_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        Long oldLocked = session.getLockedTarget(playerGuid);

        SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        boolean okToUse;
        switch (targetMode) {
            case 1 -> {
                // 瀵归綈 C++锛氫复鏃舵妸閿佸畾鐩爣鏀逛负鑷繁锛岀劧鍚庡厑璁搁噴鏀俱€?
                session.setLockedTarget(playerGuid, unit.getObjectId());
                okToUse = !cfg.isRequiresTarget() || cfg.isCanTargetSelf();
            }
            case 4 -> {
                // "鏃犳潯浠?锛氫笉鍋氶樀钀ユ牎楠岋紝浣嗚嫢鎶€鑳介渶瑕佺洰鏍囷紝鑷冲皯瑕佹眰褰撳墠鏈夐攣瀹氱洰鏍囥€?
                if (!cfg.isRequiresTarget()) {
                    okToUse = true;
                } else {
                    Long locked = session.getLockedTarget(playerGuid);
                    GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                    okToUse = t != null && !t.isDead();
                }
            }
            case 2 -> {
                Long locked = session.getLockedTarget(playerGuid);
                GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                okToUse = (t != null && !t.isDead() && GameObjectCamp.isEnemy(unit.getCamp(), t.getCamp()))
                        && (!cfg.isRequiresTarget() || cfg.isCanTargetEnemy());
            }
            case 3 -> {
                Long locked = session.getLockedTarget(playerGuid);
                GameUnit t = (locked != null && locked > 0) ? session.getUnit(locked) : null;
                okToUse = (t != null && !t.isDead() && !GameObjectCamp.isEnemy(unit.getCamp(), t.getCamp()))
                        && (!cfg.isRequiresTarget() || cfg.isCanTargetAlly() || cfg.isCanTargetSelf());
            }
            default -> okToUse = false;
        }


        if (!okToUse) {
            return Result.FAILURE;
        }

        int goodsPos = resolveGoodsPosIfAny(unit, skillId);
        if (goodsPos >= 0) {
            GCToSS.UseGoods msg = GCToSS.UseGoods.newBuilder().setGoodspos(goodsPos).build();
            session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE, msg.toByteArray());
        } else {
            GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder().setSkillid(skillId).build();
            session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray());
        }

        // 瀵归綈 C++锛氬鏋滀复鏃舵敼杩囬攣瀹氱洰鏍囷紝閲婃斁鍚庢仮澶嶃€?
        Long curLocked = session.getLockedTarget(playerGuid);
        if (oldLocked != null && oldLocked > 0 && curLocked != null && curLocked > 0 && !oldLocked.equals(curLocked)) {
            session.setLockedTarget(playerGuid, oldLocked);
        }

        lastUseAt = now;
        return Result.RUNNING;
    }

    /**
     * 瀵归綈 C++ `Hero::GetGoodsSkillMap()`锛氬鏋滆 skillId 鏉ヨ嚜鐗╁搧妲斤紝鍒欒繑鍥?goodspos锛涘惁鍒欒繑鍥?-1銆?
     */
    private static int resolveGoodsPosIfAny(GameUnit unit, int skillId) {
        if (!(unit instanceof Hero hero) || skillId <= 0) {
            return -1;
        }
        for (int pos = 0; pos < hero.getGoodsSlotSize(); pos++) {
            if (hero.getGoodsSkillIdAt(pos) == skillId && hero.getGoodsCountAt(pos) > 0) {
                return pos;
            }
        }
        return -1;
    }
}

