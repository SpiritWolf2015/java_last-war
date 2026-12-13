package com.gzc.just.play.last.war.sceneserver.battle.move;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;

/**
 * 方向移动结果 DTO：承载 MoveDir 请求的归一化方向与速度。
 * <p>
 * 由 {@link BattleMovementAppService} 产出，
 * {@link BattleMovementMessageService} 透传给协议层。成功判定见 {@link MoveDirResultService}。
 */
@Getter
@Setter
public class MoveDirResult implements InBattlePojo {

    private int errorCode;

    private double normalizedDirX;

    private double normalizedDirZ;

    private double speed;

}
