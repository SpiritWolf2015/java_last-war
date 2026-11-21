package com.gzc.just.play.last.war.sceneserver.battle.move;


/**
 * 方向移动结果的成功判定服务。
 *
 * <p>{@link MoveDirResult} 是纯数据载体，其成功判定按贫血化判据落在服务层。
 */
public final class MoveDirResultUtils {

    private static final int ERR_OK = 0;

    private MoveDirResultUtils() {
    }

    /**
     * 判断移动方向归一化是否成功（错误码为 0）。
     *
     * @param result 方向移动结果
     * @return 成功返回 true
     */
    public static boolean isSuccess(MoveDirResult result) {
        return result.getErrorCode() == ERR_OK;
    }
}
