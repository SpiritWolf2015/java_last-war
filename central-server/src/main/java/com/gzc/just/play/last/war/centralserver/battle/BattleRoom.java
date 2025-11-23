package com.gzc.just.play.last.war.centralserver.battle;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.persistence.*;
import java.util.List;

/**
 * Battle Room - 表示一场战斗房间
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "battle_room")
public class BattleRoom {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "battle_id", nullable = false)
    private Long battleId;
    
    @Column(name = "team1_leader_id", nullable = false)
    private Long team1LeaderId;
    
    @Column(name = "team2_leader_id", nullable = false)
    private Long team2LeaderId;
    
    @Column(name = "status", nullable = false)
    private String status = "WAITING"; // WAITING, PLAYING, FINISHED
    
    @Column(name = "create_time", nullable = false)
    private Long createTime;
    
    @Column(name = "start_time")
    private Long startTime;
    
    @Column(name = "end_time")
    private Long endTime;
    
    @Column(name = "max_players", nullable = false)
    private Integer maxPlayers = 10;
    
    @Transient
    private List<Long> team1Players;
    
    @Transient
    private List<Long> team2Players;
    
    public Long getRoomId() {
        return id;
    }
}
