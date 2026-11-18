package com.gzc.just.play.last.war.sceneserver.battle.manager;

import lombok.Getter;
import lombok.ToString;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * Scene 侧的用户网络信息表：对齐 C++ 的 guid -> (gsid,gcnid)
 * - guid：稳定用户标识
 * - gsid：Gate 服务器 ID
 * - gcnid：Gate 上的 GC session id（nsid）
 * <p>
 * 需要在 OneUserOnline/Offline、NotifyUsetNetInfoChange 等事件中更新。
 */
@Getter
@ToString
public final class UserNetInfo implements InBattlePojo {
    /** Gate 服务器 ID（gsid）。 */
    private final int gateServerId;

    /** Gate 上的 GC session id（gcnid / nsid）。 */
    private final int gameClientNetId;

    public UserNetInfo(int gateServerId, int gameClientNetId) {
        this.gateServerId = gateServerId;
        this.gameClientNetId = gameClientNetId;
    }
}
