package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.ArrayList;
import java.util.List;

/**
 * 瀵归綈 C++ `SkillInDist`锛氳繃婊ゆ帀鈥滀笉鍦ㄦ柦娉曡窛绂诲唴鈥濈殑鍊欓€夋妧鑳姐€?
 */
public class RobotSkillInDistCondition extends ConditionNode {

    public RobotSkillInDistCondition(String name) {
        super(name);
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


        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        List<Integer> candidates = mem.getCandidates();
        if (candidates == null || candidates.isEmpty()) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();
        double d2 = hasValidTarget ? RobotBtUtil.dist2(unit, target) : 0.0;

        ArrayList<Integer> ok = new ArrayList<>();
        for (Integer idObj : candidates) {
            int id = idObj != null ? idObj : 0;
            if (id <= 0) {
                continue;
            }
            SkillConfig cfg = cfgMgr.getSkillConfig(id);
            if (cfg == null) {
                continue;
            }

            // ===== self/no-target 琛ラ綈 =====
            // 褰撴病鏈夐攣瀹氱洰鏍囨椂锛?
            // - 涓嶉渶瑕佺洰鏍囩殑鎶€鑳斤細鍙洿鎺ラ噴鏀?
            // - 鍙鑷繁閲婃斁鐨勬妧鑳斤細浠?self 浣滀负鐩爣锛堣窛绂?0锛夐€氳繃璺濈杩囨护
            // 鍏朵綑闇€瑕佺洰鏍囦笖涓嶈兘瀵硅嚜宸遍噴鏀剧殑鎶€鑳斤細鏈妭鐐圭洿鎺ヨ繃婊ゆ帀銆?
            if (!hasValidTarget) {
                if (!cfg.isRequiresTarget() || cfg.isCanTargetSelf()) {
                    ok.add(id);
                }
                continue;
            }

            float r = cfg.getCastRange();
            if (r <= 0f) {
                ok.add(id);
                continue;
            }
            double r2 = (double) r * (double) r;
            if (d2 <= r2) {
                ok.add(id);
            }
        }


        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));

        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
