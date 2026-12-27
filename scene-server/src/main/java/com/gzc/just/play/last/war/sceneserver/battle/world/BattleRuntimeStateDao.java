package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

/**
 * 战斗运行态的 dao 承载者：由图提供本场唯一状态容器，dao 独占 pojo 所有权。
 *
 * <p>上层 service SHALL 经具名查询 / 更新入口访问，SHALL NOT 以字段持有
 * {@link BattleRuntimeState}；本类由 {@code @BattleScope} 编译期图构造。
 */
@BattleScope
public class BattleRuntimeStateDao implements InBattleDao {

    private final BattleRuntimeState state;

    /** 由图注入本场唯一的状态容器。 */
    @Inject
    public BattleRuntimeStateDao(BattleRuntimeState state) {
        this.state = state;
    }

    /** 查询战斗元数据。 */
    public BattleInfo queryBattleInfo() {
        return state.getBattleInfo();
    }

    /** 查询战斗业务状态。 */
    public BattleState queryBattleState() {
        return state.getBattleState();
    }

    /** 查询地图 ID。 */
    public Integer queryMapId() {
        return state.getMapId();
    }

    /** 查询战斗创建时间。 */
    public long queryCreationTime() {
        return state.getCreationTime();
    }

    /** 查询 actor 权威时间。 */
    public long queryBattleTimeMillis() {
        return state.getCurrentBattleTimeMillis();
    }

    /** 具名更新 actor 权威时间。 */
    public void updateBattleTimeMillis(long value) {
        state.setCurrentBattleTimeMillis(value);
    }

    /** 具名更新战斗业务状态。 */
    public void updateBattleState(BattleState value) {
        state.setBattleState(value);
    }
}
