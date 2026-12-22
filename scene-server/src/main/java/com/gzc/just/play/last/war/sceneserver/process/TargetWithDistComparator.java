package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Comparator;

/** 按距离平方升序比较候选目标，近的优先。 */
public class TargetWithDistComparator implements Comparator<TargetWithDist> {

    @Override
    public int compare(TargetWithDist a, TargetWithDist b) {
        return Double.compare(a.dist2, b.dist2);
    }
}
