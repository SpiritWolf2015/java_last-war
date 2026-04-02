package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鏈哄櫒浜鸿涓烘爲杩愯鏃跺皬鍐呭瓨锛氱敤浜庤法鑺傜偣浼犻€掆€滃噯澶囨妧鑳?杩囨护缁撴灉/閫夋嫨缁撴灉鈥濄€?
 * <p>
 * 璇存槑锛氬綋鍓?BehaviorTree 鑺傜偣 tick 鍏ュ弬鍙湁 unit锛屽洜姝ょ敤 objGuid 鍋?key 瀛樹竴浠借交閲忛粦鏉裤€?
 */
public final class RobotSkillMemory {

    private RobotSkillMemory() {
    }

    static final class Memory {
        private volatile long lastPrepareAtMillis;
        private volatile int selectedSkillId;
        private volatile List<Integer> candidateSkillIds = Collections.emptyList();

        // ==================== BuyItem(90002) 鐘舵€侊紙瀵归綈 C++ AI::GetNextBuyItemIndex/OnBoughtOneItem锛?====================
        private volatile int nextBuyItemIndex;
        private volatile long lastBuyAtMillis;

        // ==================== GameInStartTime(80001) 鐘舵€?====================
        private volatile int startWaitMillis;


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
