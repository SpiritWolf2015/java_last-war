package com.gzc.just.play.last.war.common.share.persistence;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Date;

/**
 * Base entity class
 * Contains common fields for all entities
 */
@MappedSuperclass
public abstract class BaseEntity implements Serializable {
    
    /**
     * Primary key
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    protected Long id;
    
    /**
     * Create time
     */
    @Column(name = "create_time", nullable = false)
    protected Long createTime;
    
    /**
     * Update time
     */
    @Column(name = "update_time")
    protected Long updateTime;
    
    /**
     * Creator ID
     */
    @Column(name = "creator_id")
    protected Long creatorId;
    
    /**
     * Updater ID
     */
    @Column(name = "updater_id")
    protected Long updaterId;
    
    /**
     * Whether deleted (soft delete flag)
     */
    @Column(name = "deleted")
    protected Boolean deleted = false;
    
    /**
     * Version (for optimistic locking)
     */
    @Version
    protected Long version;
    
    /**
     * Entity type identifier
     */
    @Transient
    private String entityType;
    
    /**
     * Entity name
     */
    @Transient
    private String entityName;
    
    // Getters and setters
    public Long getId() {
        return id;
    }
    
    public void setId(Long id) {
        this.id = id;
    }
    
    public Long getCreateTime() {
        return createTime;
    }
    
    public void setCreateTime(Long createTime) {
        this.createTime = createTime;
    }
    
    public Long getUpdateTime() {
        return updateTime;
    }
    
    public void setUpdateTime(Long updateTime) {
        this.updateTime = updateTime;
    }
    
    public Long getCreatorId() {
        return creatorId;
    }
    
    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }
    
    public Long getUpdaterId() {
        return updaterId;
    }
    
    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }
    
    public Boolean getDeleted() {
        return deleted;
    }
    
    public void setDeleted(Boolean deleted) {
        this.deleted = deleted;
    }
    
    public Long getVersion() {
        return version;
    }
    
    public void setVersion(Long version) {
        this.version = version;
    }
    
    /**
     * JPA lifecycle callback - save
     */
    @PrePersist
    protected void onCreate() {
        if (createTime == null) {
            createTime = System.currentTimeMillis();
        }
        if (updateTime == null) {
            updateTime = createTime;
        }
        if (deleted == null) {
            deleted = false;
        }
    }
    
    /**
     * JPA lifecycle callback - update
     */
    @PreUpdate
    protected void onUpdate() {
        updateTime = System.currentTimeMillis();
    }
    
    /**
     * Get entity type
     */
    public String getEntityType() {
        if (entityType == null) {
            entityType = this.getClass().getSimpleName();
        }
        return entityType;
    }
    
    /**
     * Get entity name
     */
    public String getEntityName() {
        if (entityName == null) {
            entityName = this.getClass().getSimpleName();
        }
        return entityName;
    }
    
    /**
     * Soft delete
     */
    public void softDelete() {
        this.deleted = true;
        this.updateTime = System.currentTimeMillis();
    }
    
    /**
     * Restore (cancel soft delete)
     */
    public void restore() {
        this.deleted = false;
        this.updateTime = System.currentTimeMillis();
    }
    
    /**
     * Determine if deleted
     */
    public boolean isDeleted() {
        return deleted != null && deleted;
    }
    
    /**
     * Get create time as Date object
     */
    public Date getCreateDate() {
        return createTime != null ? new Date(createTime) : null;
    }
    
    /**
     * Get update time as Date object
     */
    public Date getUpdateDate() {
        return updateTime != null ? new Date(updateTime) : null;
    }
}