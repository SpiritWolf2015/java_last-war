package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 本场战斗创建入参的 dao 承载者：由图绑定 {@link BattleSeed}，dao 独占 pojo 所有权。
 *
 * <p>心跳系统 SHALL 经具名查询入口取战斗元数据，SHALL NOT 以字段持有 seed；
 * 本类由 {@code @BattleScope} 编译期图构造。
 */
@BattleScope
public class BattleSeedDao implements InBattleDao {

    private final BattleSeed seed;

    /** 由图注入本场战斗创建入参。 */
    @Inject
    public BattleSeedDao(BattleSeed seed) {
        this.seed = seed;
    }

    /** 查询本场战斗元数据。 */
    public BattleInfo queryBattleInfo() {
        return seed.getBattleInfo();
    }
}
