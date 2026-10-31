package com.gzc.just.play.last.war.centralserver.battle.model;




import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;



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



    // Getter 与 Setter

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
        // 房间名由 id 推导，空实现
    }

    public Long getCreateTime() {
        return System.currentTimeMillis();
    }

    public void setCreateTime(Long createTime) {
        // 创建时间在构造时已设置，空实现
    }

}
