package com.gzc.just.play.last.war.robotclient.ai;

import java.util.Random;

import com.gzc.just.play.last.war.robotclient.AIState;
import com.gzc.just.play.last.war.robotclient.PlayerState;
import com.gzc.just.play.last.war.robotclient.RobotAI;
import com.gzc.just.play.last.war.robotclient.RobotPlayer;

/**
 * 移动 AI
 * 对应 C++ 版本的 CPlayerMoveAI
 */
public class MoveAI extends RobotAI {
    private final Random random = new Random();

    // 移动相关参数
    private long lastMoveTime = 0;

    private static final long MOVE_INTERVAL = 3000; // 移动间隔 3 秒

    public MoveAI(RobotPlayer player) {
        super(player);
    }

    @Override
    public int begin() {
        logInfo("Move AI started");
        return 0;
    }

    @Override
    public int update(long currentTime) {
        if (getAIState() == AIState.RUNNING) {
            // 判断是否到达移动时机
            if (currentTime - lastMoveTime > MOVE_INTERVAL) {
                // 执行随机移动
                performRandomMove();
                lastMoveTime = currentTime;

                // 返回 AI 继续运行
                setAIState(AIState.RUNNING);
                return 1;
            }
        }

        return 0;
    }

    @Override
    public int end() {
        logInfo("Move AI ended");
        setAIState(AIState.CLEARED);
        return 0;
    }

    /**
     * 执行随机移动
     */
    private void performRandomMove() {
        // 在合理范围内生成随机坐标
        double x = (random.nextDouble() * 200) - 100; // 范围 -100 到 100
        double y = (random.nextDouble() * 200) - 100; // 范围 -100 到 100
        double z = 0; // 平地

        // 更新玩家坐标
        getPlayer().updateState(PlayerState.MOVING, x, y, z);

        logInfo("Robot {} moved to position ({}, {}, {})",
            getPlayer().getRobotId(), x, y, z);
    }
}
