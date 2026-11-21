package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.Comparator;

/** 按 RobotAICfg.id 升序比较，用于行为树父子关系建链顺序。 */
public class RobotAICfgIdComparator implements Comparator<RobotAICfg> {

    @Override
    public int compare(RobotAICfg a, RobotAICfg b) {
        int ai = a != null ? a.id : 0;
        int bi = b != null ? b.id : 0;
        return Integer.compare(ai, bi);
    }
}
