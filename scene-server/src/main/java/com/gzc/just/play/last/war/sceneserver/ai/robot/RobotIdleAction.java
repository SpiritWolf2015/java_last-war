package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 绌洪棽琛屼负锛氬綋鍓嶉樁娈典笉鍋氫换浣曚簨銆?
 */
public class RobotIdleAction extends ActionNode {

    public RobotIdleAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        return Result.SUCCESS;
    }
}
