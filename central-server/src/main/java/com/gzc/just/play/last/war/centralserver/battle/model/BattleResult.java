package com.gzc.just.play.last.war.centralserver.battle.model;

/** 战斗结果。 */
public class BattleResult {
    long winnerId;

    int winnerScore;

    int loserScore;

    long battleDuration;

    public BattleResult() {
    }

    public BattleResult(long winnerId, int winnerScore, int loserScore, long battleDuration) {
        this.winnerId = winnerId;
        this.winnerScore = winnerScore;
        this.loserScore = loserScore;
        this.battleDuration = battleDuration;
    }

    public long getWinnerId() {
        return winnerId;
    }

    public void setWinnerId(long winnerId) {
        this.winnerId = winnerId;
    }

    public int getWinnerScore() {
        return winnerScore;
    }

    public void setWinnerScore(int winnerScore) {
        this.winnerScore = winnerScore;
    }

    public int getLoserScore() {
        return loserScore;
    }

    public void setLoserScore(int loserScore) {
        this.loserScore = loserScore;
    }

    public long getBattleDuration() {
        return battleDuration;
    }

    public void setBattleDuration(long battleDuration) {
        this.battleDuration = battleDuration;
    }

    @Override
    public String toString() {
        return "BattleResult{" +
            "winnerId=" + winnerId +
            ", winnerScore=" + winnerScore +
            ", loserScore=" + loserScore +
            ", battleDuration=" + battleDuration +
            '}';
    }
}
