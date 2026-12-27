package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Random;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 身份与 ID 能力的 L0 承载者：把 {@link BattleIdentityAccess} 的 9 个方法委托到 per-battle
 * 的共享状态容器与运行时上下文。
 *
 * <p>阶段 A 第五批：{@code BattleRuntimeContext} 与 {@code BattleRuntimeState} 均由
 * {@code @BattleScope} 图提供，根对象与本承载者持有同一实例，因此 ID 序列、随机源与
 * 战斗运行态 SHALL NOT 出现两份状态。本类只依赖 L0 叶子对象，SHALL NOT 反向依赖
 * 战斗根对象或任何战斗级 service。
 *
 * <p>阶段 A 不动 {@code BattleSession} 的方法体：根对象仍实现该窄接口并薄转发到同一批
 * 叶子对象，两条实现路径行为逐字等价。
 */
@BattleScope
public class BattleIdentityAccessImpl implements BattleIdentityAccess, InBattleService {

    private final BattleRuntimeContext runtimeContext;

    private final BattleRuntimeStateDao stateDao;

    /**
     * 由图注入本场战斗唯一的两份 L0 叶子对象。
     *
     * @param runtimeContext 随机源与战斗内 ID 序列
     * @param stateDao 战斗运行态 dao 承载者
     */
    @Inject
    public BattleIdentityAccessImpl(BattleRuntimeContext runtimeContext, BattleRuntimeStateDao stateDao) {
        this.runtimeContext = runtimeContext;
        this.stateDao = stateDao;
    }

    @Override
    public long getBattleId() {
        return runtimeContext.getBattleId();
    }

    @Override
    public BattleInfo getBattleInfo() {
        return stateDao.queryBattleInfo();
    }

    @Override
    public Integer getMapId() {
        return stateDao.queryMapId();
    }

    @Override
    public long getCreationTime() {
        return stateDao.queryCreationTime();
    }

    @Override
    public long getCurrentBattleTimeMillis() {
        return stateDao.queryBattleTimeMillis();
    }

    @Override
    public Random getRandom() {
        return runtimeContext.getRandom();
    }

    @Override
    public int nextRandomInt(int bound) {
        return runtimeContext.nextRandomInt(bound);
    }

    @Override
    public long nextSummonObjGuid() {
        return runtimeContext.nextSummonObjGuid();
    }

    @Override
    public int nextUniqueEffectId() {
        return runtimeContext.nextUniqueEffectId();
    }
}
