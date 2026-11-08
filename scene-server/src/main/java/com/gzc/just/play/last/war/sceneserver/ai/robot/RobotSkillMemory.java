package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 机器人行为树运行时小内存：用于跨节点传递“准备技能/过滤结果/选择结果”。
 * <p>
 * 说明：当前 BehaviorTree 节点 tick 入参只有 unit，因此用 objGuid 做 key 存一份轻量黑板。
 */
public final class RobotSkillMemory implements InBattleService {

    private RobotSkillMemory() {
    }

    static final class Memory {
        private long lastPrepareAtMillis;

        private int selectedSkillId;

        private List<Integer> candidateSkillIds = Collections.emptyList();

        // ==================== BuyItem(90002) 状态（对齐 C++ AI::GetNextBuyItemIndex/OnBoughtOneItem） ====================
        private int nextBuyItemIndex;

        private long lastBuyAtMillis;

        // ==================== GameInStartTime(80001) 状态 ====================
        private int startWaitMillis;

        void setCandidates(List<Integer> ids, long nowMillis) {
            this.candidateSkillIds = (ids == null) ? Collections.emptyList() : new ArrayList<>(ids);
            this.lastPrepareAtMillis = nowMillis;
        }

        List<Integer> getCandidates() {
            return candidateSkillIds;
        }

        long getLastPrepareAtMillis() {
            return lastPrepareAtMillis;
        }

        int getSelectedSkillId() {
            return selectedSkillId;
        }

        void setSelectedSkillId(int selectedSkillId) {
            this.selectedSkillId = Math.max(0, selectedSkillId);
        }

        void clearSelected() {
            this.selectedSkillId = 0;
        }

        int getNextBuyItemIndex() {
            return nextBuyItemIndex;
        }

        void advanceBuyItemIndex() {
            this.nextBuyItemIndex++;
        }

        long getLastBuyAtMillis() {
            return lastBuyAtMillis;
        }

        void setLastBuyAtMillis(long lastBuyAtMillis) {
            this.lastBuyAtMillis = lastBuyAtMillis;
        }

        int getStartWaitMillis() {
            return startWaitMillis;
        }

        void setStartWaitMillis(int startWaitMillis) {
            this.startWaitMillis = Math.max(0, startWaitMillis);
        }

    }

    private static final ConcurrentHashMap<Long, Memory> MEM = new ConcurrentHashMap<>();

    static Memory of(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return null;
        }
        return MEM.computeIfAbsent(heroObjGuid, k -> new Memory());
    }

    public static void clear(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        MEM.remove(heroObjGuid);
    }

}
