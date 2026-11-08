package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 方向移动结果 DTO：承载 MoveDir 请求的归一化方向与速度。
 * <p>
 * 由 {@link BattleMovementAppService} 产出，
 * {@link com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler} 透传给协议层。
 */
public class MoveDirResult implements InBattlePojo {

    private static final int ERR_OK = 0;

    private int errorCode;

    private double normalizedDirX;

    private double normalizedDirZ;

    private double speed;

    public int getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(int errorCode) {
        this.errorCode = errorCode;
    }

    public double getNormalizedDirX() {
        return normalizedDirX;
    }

    public void setNormalizedDirX(double normalizedDirX) {
        this.normalizedDirX = normalizedDirX;
    }

    public double getNormalizedDirZ() {
        return normalizedDirZ;
    }

    public void setNormalizedDirZ(double normalizedDirZ) {
        this.normalizedDirZ = normalizedDirZ;
    }

    public double getSpeed() {
        return speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }

    public boolean isSuccess() {
        return errorCode == ERR_OK;
    }
}
