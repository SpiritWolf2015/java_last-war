package com.gzc.just.play.last.war.sceneserver.process;

import java.util.HashMap;
import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetInfo;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;

/**
 * 用户网络索引表：
 * - guid -> UserNetInfo（用户网络信息）
 * - (gsid,gcnid) -> guid
 * <p>
 * 只负责索引维护与查询，不负责业务路由策略。
 */
@Singleton
public class UserNetRegistry implements ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public UserNetRegistry() {
    }

    private final HashMap<Long, UserNetInfo> guidToNetInfo = new HashMap<>();

    private final HashMap<Long, Long> netInfoToGuid = new HashMap<>();

    private static long packNetInfoKey(int gateServerId, int gameClientNetId) {
        return (((long) gateServerId) << 32) | (gameClientNetId & 0xffffffffL);
    }

    /**
     * 更新 guid -> (gsid,gcnid) 映射，并维护反向 netInfo -> guid 索引。
     */
    public void updateUserNetInfo(long guid, int gateServerId, int gameClientNetId) {
        UserNetInfo newInfo = new UserNetInfo(gateServerId, gameClientNetId);
        UserNetInfo oldInfo = guidToNetInfo.put(guid, newInfo);
        if (oldInfo != null) {
            netInfoToGuid.remove(packNetInfoKey(oldInfo.getGateServerId(), oldInfo.getGameClientNetId()), guid);
        }
        netInfoToGuid.put(packNetInfoKey(gateServerId, gameClientNetId), guid);
    }

    /**
     * 清理 guid 网络索引。
     */
    public void clearUserNetInfo(long guid) {
        UserNetInfo old = guidToNetInfo.remove(guid);
        if (old != null) {
            netInfoToGuid.remove(packNetInfoKey(old.getGateServerId(), old.getGameClientNetId()), guid);
        }
    }

    /** 按主键查询用户网络信息快照，dao 完全拥有 pojo，SHALL NOT 把 pojo 交给上层。 */
    public UserNetSnapshot queryUserNetSnapshot(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info == null ? null : new UserNetSnapshot(info.getGateServerId(), info.getGameClientNetId());
    }

    public Integer getUserGateServerId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGateServerId() : null;
    }

    public Integer getUserGcNetId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGameClientNetId() : null;
    }

    public Long resolveGuidByNetInfo(int gateServerId, int gameClientNetId) {
        return netInfoToGuid.get(packNetInfoKey(gateServerId, gameClientNetId));
    }

    public int getTrackedNetUserCount() {
        return guidToNetInfo.size();
    }

    public void clear() {
        guidToNetInfo.clear();
        netInfoToGuid.clear();
    }
}
