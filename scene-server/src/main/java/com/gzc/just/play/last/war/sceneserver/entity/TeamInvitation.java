package com.gzc.just.play.last.war.sceneserver.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 队伍邀请实体类
 */
@Entity
@Table(name = "team_invitations")
public class TeamInvitation {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "team_id", nullable = false)
    private Long teamId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", referencedColumnName = "team_id", insertable = false, updatable = false)
    private Team team;
    
    @Column(name = "inviter_id", nullable = false)
    private Long inviterId;
    
    @Column(name = "invitee_id", nullable = false)
    private Long inviteeId;
    
    @Column(name = "status", nullable = false)
    private Integer status; // 0-待处理, 1-已接受, 2-已拒绝, 3-已过期
    
    @Column(name = "invitation_time", nullable = false)
    private LocalDateTime invitationTime;
    
    @Column(name = "response_time")
    private LocalDateTime responseTime;
    
    @Column(name = "message")
    private String message;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    // 构造函数
    public TeamInvitation() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        this.status = 0; // 默认状态：待处理
    }
    
    public TeamInvitation(Long teamId, Long inviterId, Long inviteeId, String message) {
        this();
        this.teamId = teamId;
        this.inviterId = inviterId;
        this.inviteeId = inviteeId;
        this.message = message;
        this.invitationTime = LocalDateTime.now();
    }
    
    // Getter和Setter方法
    public Long getId() {
        return id;
    }
    
    public void setId(Long id) {
        this.id = id;
    }
    
    public Long getTeamId() {
        return teamId;
    }
    
    public void setTeamId(Long teamId) {
        this.teamId = teamId;
    }
    
    public Team getTeam() {
        return team;
    }
    
    public void setTeam(Team team) {
        this.team = team;
    }
    
    public Long getInviterId() {
        return inviterId;
    }
    
    public void setInviterId(Long inviterId) {
        this.inviterId = inviterId;
    }
    
    public Long getInviteeId() {
        return inviteeId;
    }
    
    public void setInviteeId(Long inviteeId) {
        this.inviteeId = inviteeId;
    }
    
    public Integer getStatus() {
        return status;
    }
    
    public void setStatus(Integer status) {
        this.status = status;
    }
    
    public LocalDateTime getInvitationTime() {
        return invitationTime;
    }
    
    public void setInvitationTime(LocalDateTime invitationTime) {
        this.invitationTime = invitationTime;
    }
    
    public LocalDateTime getResponseTime() {
        return responseTime;
    }
    
    public void setResponseTime(LocalDateTime responseTime) {
        this.responseTime = responseTime;
    }
    
    public String getMessage() {
        return message;
    }
    
    public void setMessage(String message) {
        this.message = message;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
    
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
    
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
    
    // 业务方法
    public void accept() {
        this.status = 1;
        this.responseTime = LocalDateTime.now();
    }
    
    public void reject() {
        this.status = 2;
        this.responseTime = LocalDateTime.now();
    }
    
    public void expire() {
        this.status = 3;
        this.responseTime = LocalDateTime.now();
    }
    
    public boolean isPending() {
        return this.status == 0;
    }
    
    public boolean isAccepted() {
        return this.status == 1;
    }
    
    public boolean isRejected() {
        return this.status == 2;
    }
    
    public boolean isExpired() {
        return this.status == 3;
    }
    
    @Override
    public String toString() {
        return "TeamInvitation{" +
                "id=" + id +
                ", teamId=" + teamId +
                ", inviterId=" + inviterId +
                ", inviteeId=" + inviteeId +
                ", status=" + status +
                ", invitationTime=" + invitationTime +
                ", responseTime=" + responseTime +
                ", message='" + message + '\'' +
                '}';
    }
}