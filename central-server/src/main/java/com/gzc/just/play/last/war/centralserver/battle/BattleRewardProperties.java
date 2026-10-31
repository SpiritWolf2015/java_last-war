package com.gzc.just.play.last.war.centralserver.battle;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Central 战斗结算奖励配置。
 * 当前先落到应用配置，后续可继续接到 `game_configs` 或运营配置中心。
 */
@Component
@ConfigurationProperties(prefix = "central.battle.reward")
public class BattleRewardProperties {

    private final Exp exp = new Exp();

    private final Gold gold = new Gold();

    public Exp getExp() {
        return exp;
    }

    public Gold getGold() {
        return gold;
    }

    public static class Exp {
        private int timelineBegin = 20;

        private int timelineEnd = 40;

        private int timeFixed = 20;

        private double winLevelPower = 1.3D;

        private int winTimeCoefficient = 2;

        private int winLevelCoefficient = 2;

        private int winBase = 125;

        private double loseLevelPower = 1.1D;

        private int loseTimeCoefficient = 1;

        private int loseLevelCoefficient = 1;

        private int loseBase = 100;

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

    public static class Gold {
        private int timelineBegin = 10;

        private int timelineMid = 20;

        private int timelineEnd = 55;

        private int timeFixed = 20;

        private int winTimeCoefficient = 10;

        private int winBase = 100;

        private int loseTimeCoefficient = 3;

        private int loseBase = 30;

        private final FirstVictory firstVictory = new FirstVictory();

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

    public static class FirstVictory {
        private int timeCoefficientOne = 20;

        private int base = 200;

        private int timeCoefficientTwo = 2;

        public int getTimeCoefficientOne() {
            return timeCoefficientOne;
        }

        public void setTimeCoefficientOne(int timeCoefficientOne) {
            this.timeCoefficientOne = timeCoefficientOne;
        }

        public int getBase() {
            return base;
        }

        public void setBase(int base) {
            this.base = base;
        }

        public int getTimeCoefficientTwo() {
            return timeCoefficientTwo;
        }

        public void setTimeCoefficientTwo(int timeCoefficientTwo) {
            this.timeCoefficientTwo = timeCoefficientTwo;
        }
    }
}
