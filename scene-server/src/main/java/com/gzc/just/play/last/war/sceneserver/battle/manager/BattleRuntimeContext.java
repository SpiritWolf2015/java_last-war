package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

/**
 * battle 运行时上下文：统一承接随机源与战斗内 ID 序列。
 */
public class BattleRuntimeContext {

    private final long battleId;

    /** battle 内统一随机源（用于暴击/闪避/概率触发等）。 */
    private final Random rng;

    /** 记录 seed 便于日志与回放。 */
    private volatile long randomSeed;

    /** 召唤物 objguid 生成器（低 32 位使用高位标记避免与英雄 idx 冲突）。 */
    private final AtomicLong summonObjGuidSeq = new AtomicLong(0);

    /** 对齐 C++ battle->GetUniqueEffectID()：战斗内效果实例 ID 生成器。 */
    private final AtomicLong uniqueEffectIdSeq = new AtomicLong(0);

    public BattleRuntimeContext(long battleId) {
        this.battleId = battleId;
        long seed = System.currentTimeMillis() / 1000L;
        if (seed <= 0L) {
            seed = 1L;
        }
        this.randomSeed = seed;
        this.rng = new Random(seed);
    }

    public Random getRandom() {
        return rng;
    }

    public int nextRandomInt(int bound) {
        if (bound <= 0) {
            return 0;
        }
        return rng.nextInt(bound);
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long seed) {
        this.randomSeed = seed;
        this.rng.setSeed(seed);
    }

    public long nextSummonObjGuid() {
        long seq = summonObjGuidSeq.incrementAndGet();
        long low = 0x80000000L | (seq & 0x7fffffffL);
        return (battleId << 32) | (low & 0xffffffffL);
    }

    public long nextUniqueEffectId() {
        long seq = uniqueEffectIdSeq.incrementAndGet();
        return (battleId << 32) | (seq & 0xffffffffL);
    }
}
