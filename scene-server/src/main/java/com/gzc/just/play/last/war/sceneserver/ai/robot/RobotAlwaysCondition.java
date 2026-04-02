package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Java 渚х‖缂栫爜鍏滃簳鏍戣緟鍔╂潯浠讹細鎭掓垚鍔熴€?
 *
 * 鐢ㄤ簬鍦ㄥ榻?C++ Sequence鈥滃繀椤诲寘鍚潪 Action 鑺傜偣鈥濈害鏉熸椂锛?
 * 缁欑函鍔ㄤ綔鍒嗘敮琛ヤ竴涓ǔ瀹?guard銆?
 */
final class RobotAlwaysCondition extends ConditionNode {

    RobotAlwaysCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        lastResult = Result.SUCCESS;
        return lastResult;
    }
}
