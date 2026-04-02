package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;




/**
 * 瀵归綈 C++ `SSBTreeCon_SkillOutDist(80022)`锛氭妧鑳?鏅敾鏄惁鈥滆窛绂诲鈥濄€?
 * <p>
 * 璇箟锛氬父鐢ㄤ簬椹卞姩鈥滆拷鍑?璧颁綅鈥濆垎鏀細褰撹窛绂诲鏃惰繑鍥?SUCCESS銆?
 */
public class RobotSkillOutDistCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    /** parameters[0]==1 琛ㄧず鎸夋櫘鏀昏窛绂诲垽鏂紙瀵归綈 C++ SkillInDist 鐨勭壒娈婂垎鏀級銆?*/
    private final int mode;

    public RobotSkillOutDistCondition(String name, int mode) {
        super(name);
        this.mode = mode;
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

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit target = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        boolean hasValidTarget = target != null && !target.isDead();

        // self/no-target锛氭病鏈夐攣瀹氱洰鏍囨椂锛屼笉椹卞姩鈥滆拷鍑?璧颁綅鈥濄€?
        if (!hasValidTarget) {
            return Result.FAILURE;
        }

        double d2 = RobotBtUtil.dist2(unit, target);


        // 鏅敾璺濈澶?
        if (mode == 1) {
            double range = RobotInAttackRangeConditionFallbackRange.getNormalAttackRangeOrFallback();
            return d2 > range * range ? Result.SUCCESS : Result.FAILURE;
        }

        // 鍙栧凡閫夋妧鑳斤紙鏉ヨ嚜 PrepareSkill/NotCD/InDist 閾撅級
        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        int skillId = mem != null ? mem.getSelectedSkillId() : 0;
        if (skillId <= 0) {
            // 鍏滃簳锛氳嫢娌℃湁閫変腑鐨勬妧鑳斤紝鍒欎互鏅敾璺濈涓鸿繎浼硷紝閬垮厤姘歌繙 FAILURE銆?
            SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            float r = (cfg != null && cfg.getCastRange() > 0f) ? cfg.getCastRange() : 4.5f;
            return d2 > (double) r * (double) r ? Result.SUCCESS : Result.FAILURE;
        }

        SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(skillId);
        if (cfg == null) {
            return Result.FAILURE;
        }

        float r = cfg.getCastRange();
        if (r <= 0f) {
            // 鏃犺窛绂婚檺鍒舵妧鑳斤細瑙嗕负涓嶉渶瑕佽拷鍑?
            return Result.FAILURE;
        }

        double r2 = (double) r * (double) r;
        return d2 > r2 ? Result.SUCCESS : Result.FAILURE;
    }

    /**
     * 涓轰簡澶嶇敤鏅敾璺濈鍙ｅ緞锛屼絾閬垮厤鐩存帴渚濊禆 condition 鐨勫唴閮ㄥ疄鐜帮紝鍋氫竴涓皬宸ュ叿銆?
     */
    private static final class RobotInAttackRangeConditionFallbackRange {
        private static double getNormalAttackRangeOrFallback() {
            SkillConfig cfg = SkillConfigManager.getInstance().getSkillConfig(NORMAL_ATTACK_SKILL_ID);
            if (cfg != null && cfg.getCastRange() > 0f) {
                return cfg.getCastRange();
            }
            return 4.5;
        }
    }
}
