package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetInfo;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;

/**
 * 用户网络信息的业务判定服务。
 *
 * <p>{@link UserNetInfo} 是纯数据载体，其有效性判定（gsid 与 gcnid 均为正）
 * 属于业务规则，按 controller → service → dao → pojo 单向依赖落在服务层。
 * 无状态纯判定服务，由编译期图构造并经构造器注入调用方。
 */
public final class UserNetInfoService implements InBattleService {
    @Inject
    public UserNetInfoService() {
    }

    /**
     * 判断用户网络信息是否可用于路由（gsid 与 gcnid 均为正）。
     *
     * @param info 用户网络信息，可为 null
     * @return 信息非空且 gsid、gcnid 均为正时返回 true
     */
    public boolean isValid(UserNetInfo info) {
        return info != null && info.getGateServerId() > 0 && info.getGameClientNetId() > 0;
    }
    /**
     * 判断用户网络信息快照是否可用于路由（gsid 与 gcnid 均为正）。
     *
     * @param info 用户网络信息快照，可为 null
     * @return 快照非空且 gsid、gcnid 均为正时返回 true
     */
    public boolean isValidSnapshot(UserNetSnapshot info) {
        return info != null && info.getGateServerId() > 0 && info.getGameClientNetId() > 0;
    }
}
