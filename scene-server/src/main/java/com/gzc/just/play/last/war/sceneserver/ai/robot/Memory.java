package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Memory（自 RobotSkillMemory 拆分出的顶层类型）。 */
public final class Memory {
    long lastPrepareAtMillis;

    int selectedSkillId;

    List<Integer> candidateSkillIds = Collections.emptyList();

    // ==================== BuyItem(90002) 状态（对齐 C++ AI::GetNextBuyItemIndex/OnBoughtOneItem） ====================
    int nextBuyItemIndex;

    long lastBuyAtMillis;

    // ==================== GameInStartTime(80001) 状态 ====================
    int startWaitMillis;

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
