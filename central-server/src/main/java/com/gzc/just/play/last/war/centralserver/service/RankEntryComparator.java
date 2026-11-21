package com.gzc.just.play.last.war.centralserver.service;

import java.util.Comparator;
import java.util.Map;

/** 排行榜条目按名次升序比较，替代 Map.Entry.comparingByValue 的流式排序（JVM 热更 H2）。 */
public class RankEntryComparator implements Comparator<Map.Entry<Long, Integer>> {

    @Override
    public int compare(Map.Entry<Long, Integer> left, Map.Entry<Long, Integer> right) {
        return Integer.compare(left.getValue(), right.getValue());
    }
}
