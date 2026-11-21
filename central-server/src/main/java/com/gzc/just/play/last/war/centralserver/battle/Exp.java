package com.gzc.just.play.last.war.centralserver.battle;

/** 经验奖励配置。 */
public class Exp {
    int timelineBegin = 20;

    int timelineEnd = 40;

    int timeFixed = 20;

    double winLevelPower = 1.3D;

    int winTimeCoefficient = 2;

    int winLevelCoefficient = 2;

    int winBase = 125;

    double loseLevelPower = 1.1D;

    int loseTimeCoefficient = 1;

    int loseLevelCoefficient = 1;

    int loseBase = 100;

    public int getTimelineBegin() {
        return timelineBegin;
    }

    public void setTimelineBegin(int timelineBegin) {
        this.timelineBegin = timelineBegin;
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

    public double getWinLevelPower() {
        return winLevelPower;
    }

    public void setWinLevelPower(double winLevelPower) {
        this.winLevelPower = winLevelPower;
    }

    public int getWinTimeCoefficient() {
        return winTimeCoefficient;
    }

    public void setWinTimeCoefficient(int winTimeCoefficient) {
        this.winTimeCoefficient = winTimeCoefficient;
    }

    public int getWinLevelCoefficient() {
        return winLevelCoefficient;
    }

    public void setWinLevelCoefficient(int winLevelCoefficient) {
        this.winLevelCoefficient = winLevelCoefficient;
    }

    public int getWinBase() {
        return winBase;
    }

    public void setWinBase(int winBase) {
        this.winBase = winBase;
    }

    public double getLoseLevelPower() {
        return loseLevelPower;
    }

    public void setLoseLevelPower(double loseLevelPower) {
        this.loseLevelPower = loseLevelPower;
    }

    public int getLoseTimeCoefficient() {
        return loseTimeCoefficient;
    }

    public void setLoseTimeCoefficient(int loseTimeCoefficient) {
        this.loseTimeCoefficient = loseTimeCoefficient;
    }

    public int getLoseLevelCoefficient() {
        return loseLevelCoefficient;
    }

    public void setLoseLevelCoefficient(int loseLevelCoefficient) {
        this.loseLevelCoefficient = loseLevelCoefficient;
    }

    public int getLoseBase() {
        return loseBase;
    }

    public void setLoseBase(int loseBase) {
        this.loseBase = loseBase;
    }
}
