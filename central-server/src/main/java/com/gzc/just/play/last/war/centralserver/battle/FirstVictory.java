package com.gzc.just.play.last.war.centralserver.battle;

/** 首胜奖励配置。 */
public class FirstVictory {
    int timeCoefficientOne = 20;

    int base = 200;

    int timeCoefficientTwo = 2;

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
