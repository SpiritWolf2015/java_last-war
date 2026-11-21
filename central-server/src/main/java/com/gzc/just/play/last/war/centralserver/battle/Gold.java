package com.gzc.just.play.last.war.centralserver.battle;

/** 金币奖励配置。 */
public class Gold {
    int timelineBegin = 10;

    int timelineMid = 20;

    int timelineEnd = 55;

    int timeFixed = 20;

    int winTimeCoefficient = 10;

    int winBase = 100;

    int loseTimeCoefficient = 3;

    int loseBase = 30;

    final FirstVictory firstVictory = new FirstVictory();

    public int getTimelineBegin() {
        return timelineBegin;
    }

    public void setTimelineBegin(int timelineBegin) {
        this.timelineBegin = timelineBegin;
    }

    public int getTimelineMid() {
        return timelineMid;
    }

    public void setTimelineMid(int timelineMid) {
        this.timelineMid = timelineMid;
    }

    public int getTimelineEnd() {
        return timelineEnd;
    }

    public void setTimelineEnd(int timelineEnd) {
        this.timelineEnd = timelineEnd;
    }

    public int getTimeFixed() {
        return timeFixed;
    }

    public void setTimeFixed(int timeFixed) {
        this.timeFixed = timeFixed;
    }

    public int getWinTimeCoefficient() {
        return winTimeCoefficient;
    }

    public void setWinTimeCoefficient(int winTimeCoefficient) {
        this.winTimeCoefficient = winTimeCoefficient;
    }

    public int getWinBase() {
        return winBase;
    }

    public void setWinBase(int winBase) {
        this.winBase = winBase;
    }

    public int getLoseTimeCoefficient() {
        return loseTimeCoefficient;
    }

    public void setLoseTimeCoefficient(int loseTimeCoefficient) {
        this.loseTimeCoefficient = loseTimeCoefficient;
    }

    public int getLoseBase() {
        return loseBase;
    }

    public void setLoseBase(int loseBase) {
        this.loseBase = loseBase;
    }

    public FirstVictory getFirstVictory() {
        return firstVictory;
    }
}
