package com.gzc.just.play.last.war.centralserver.matchmaking;

import java.util.Comparator;

/** 匹配请求排序比较器，替代 sorted.sort 的 lambda（JVM 热更 H2）。 */
public class MatchRequestRatingComparator implements Comparator<MatchmakingRequest> {

    @Override
    public int compare(MatchmakingRequest a, MatchmakingRequest b) {
        // 按评分从高到低排序
        int ratingCompare = Integer.compare(b.getRating(), a.getRating());
        if (ratingCompare != 0) {
            return ratingCompare;
        }
        // 评分相同，按等级排序
        return Integer.compare(b.getPlayerLevel(), a.getPlayerLevel());
    }
}
