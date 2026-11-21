package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.Comparator;

/** 按 RobotAIPathCfg.id 升序比较，null 视为 0。 */
public class RobotAIPathCfgIdComparator implements Comparator<RobotAIPathCfg> {

    @Override
    public int compare(RobotAIPathCfg a, RobotAIPathCfg b) {
        int ai = a != null ? a.id : 0;
        int bi = b != null ? b.id : 0;
        return Integer.compare(ai, bi);
    }
}
