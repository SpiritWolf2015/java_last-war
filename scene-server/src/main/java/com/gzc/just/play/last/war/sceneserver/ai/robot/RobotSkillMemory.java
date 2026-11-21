package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 机器人行为树运行时小内存：用于跨节点传递“准备技能/过滤结果/选择结果”。
 *
 * <p>按战斗对象图持有（BattleSession 构造时创建），节点经所属战斗的窄接口访问，
 * 不同战斗的状态互不共享；SHALL NOT 使用进程级静态表。
 */
public final class RobotSkillMemory implements InBattleService {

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

    private final ConcurrentHashMap<Long, Memory> mem = new ConcurrentHashMap<>();

    public Memory of(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return null;
        }
        Memory m = mem.get(heroObjGuid);
        if (m == null) {
            m = new Memory();
            mem.put(heroObjGuid, m);
        }
        return m;
    }

    public void clear(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        mem.remove(heroObjGuid);
    }

}
