package com.gzc.just.play.last.war.centralserver.quest.model;



import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;



@Entity

@Table(name = "quest_progress")

public class QuestProgress {



    @Id

    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;



    @Column(name = "player_id", nullable = false)

    private Long playerId;



    @Column(name = "quest_id", nullable = false)

    private Long questId;



    @Enumerated(EnumType.STRING)

    @Column(nullable = false)

    private Status status = Status.ACCEPTED;



    @Column(nullable = false)

    private Integer progress = 0;



    @Column(name = "accept_time")

    private Long acceptTime;



    @Column(name = "finish_time")

    private Long finishTime;



    @Column(name = "complete_time")

    private Long completeTime;



    public enum Status {

        ACCEPTED,

        IN_PROGRESS,

        COMPLETED,

        FINISHED,

        ABANDONED

    }



    public QuestProgress() {}



    public QuestProgress(Long playerId, Long questId, Status status, Integer progress) {

        this.playerId = playerId;

        this.questId = questId;

        this.status = status;

        this.progress = progress;

        this.acceptTime = System.currentTimeMillis();

    }



    // Getter 与 Setter

    public Long getId() {

        return id;

    }



    public void setId(Long id) {

        this.id = id;

    }



    public Long getPlayerId() {

        return playerId;

    }



    public void setPlayerId(Long playerId) {

        this.playerId = playerId;

    }



    public Long getQuestId() {

        return questId;

    }



    public void setQuestId(Long questId) {

        this.questId = questId;

    }



    public Status getStatus() {

        return status;

    }



    public void setStatus(Status status) {

        this.status = status;

    }



    public Integer getProgress() {

        return progress;

    }



    public void setProgress(Integer progress) {

        this.progress = progress;

    }



    public Long getAcceptTime() {

        return acceptTime;

    }



    public void setAcceptTime(Long acceptTime) {

        this.acceptTime = acceptTime;

    }



    public Long getFinishTime() {

        return finishTime;

    }



    public void setFinishTime(Long finishTime) {

        this.finishTime = finishTime;

    }



    public Long getCompleteTime() {

        return completeTime;

    }



    public void setCompleteTime(Long completeTime) {

        this.completeTime = completeTime;

    }



    @Override

    public boolean equals(Object o) {

        if (this == o) return true;

        if (o == null || getClass() != o.getClass()) return false;

        QuestProgress that = (QuestProgress) o;

        return Objects.equals(id, that.id);

    }



    @Override

    public int hashCode() {

        return Objects.hash(id);

    }



    @Override

    public String toString() {

        return "QuestProgress{" +

                "id=" + id +

                ", playerId=" + playerId +

                ", questId=" + questId +

                ", status=" + status +

                ", progress=" + progress +

                ", acceptTime=" + acceptTime +

                ", finishTime=" + finishTime +

                ", completeTime=" + completeTime +

                '}';

    }

}
