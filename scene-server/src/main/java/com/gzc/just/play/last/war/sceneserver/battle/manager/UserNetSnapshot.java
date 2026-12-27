package com.gzc.just.play.last.war.sceneserver.battle.manager;

import lombok.Getter;

/**
 * 用户网络信息的不可变只读快照，由 {@code UserNetRegistry} 的具名查询入口构造。
 *
 * <p>dao 完全拥有 {@link UserNetInfo}（pojo），向上层只发布本快照（基本类型字段），
 * SHALL NOT 把 pojo 对象交给上层；本类不声明四层契约，仅作数据流载体。
 */
@Getter
public class UserNetSnapshot {

    private final int gateServerId;

    private final int gameClientNetId;

    /**
     * @param gateServerId Gate 服务器 ID（gsid）
     * @param gameClientNetId Gate 上的 GC session id（gcnid / nsid）
     */
    public UserNetSnapshot(int gateServerId, int gameClientNetId) {
        this.gateServerId = gateServerId;
        this.gameClientNetId = gameClientNetId;
    }
}
