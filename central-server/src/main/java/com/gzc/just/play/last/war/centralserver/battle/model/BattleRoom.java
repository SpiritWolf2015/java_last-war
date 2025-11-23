package com.gzc.just.play.last.war.centralserver.battle.model;



import jakarta.persistence.*;

import java.util.*;



@Entity

@Table(name = "battle_room")

public class BattleRoom {

    

    @Id

    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;

    

    @Column(name = "battle_id", nullable = false)

    private Long battleId;

    

    @Enumerated(EnumType.STRING)

    @Column(nullable = false)

    private BattleStatus status = BattleStatus.PENDING;

    

    @Column(name = "max_players")

    private Integer maxPlayers = 10;

    

    @Column(name = "current_players")

    private Integer currentPlayers = 0;

    

    public BattleRoom() {}

    

    public BattleRoom(Long battleId, Integer maxPlayers) {

        this.battleId = battleId;

        this.maxPlayers = maxPlayers;

    }

    

    // Getters and Setters

    public Long getId() {

        return id;

    }

    

    public void setId(Long id) {

        this.id = id;

    }

    

    public Long getBattleId() {

        return battleId;

    }

    

    public void setBattleId(Long battleId) {

        this.battleId = battleId;

    }

    

    public BattleStatus getStatus() {

        return status;

    }

    

    public void setStatus(BattleStatus status) {

        this.status = status;

    }

    

    public Integer getMaxPlayers() {

        return maxPlayers;

    }

    

    public void setMaxPlayers(Integer maxPlayers) {

        this.maxPlayers = maxPlayers;

    }

    

    public Integer getCurrentPlayers() {

        return currentPlayers;

    }

    

    public void setCurrentPlayers(Integer currentPlayers) {

        this.currentPlayers = currentPlayers;

    }

    public Long getRoomId() {
        return id;
    }

    public void setRoomId(Long roomId) {
        this.id = roomId;
    }

    public Long getCreatorId() {
        return battleId;
    }

    public void setCreatorId(Long creatorId) {
        this.battleId = creatorId;
    }

    public String getRoomName() {
        return "Battle_" + id;
    }

    public void setRoomName(String roomName) {
        // Room name is derived from ID, no-op
    }

    public Long getCreateTime() {
        return System.currentTimeMillis();
    }

    public void setCreateTime(Long createTime) {
        // Create time is set at creation, no-op
    }

}

