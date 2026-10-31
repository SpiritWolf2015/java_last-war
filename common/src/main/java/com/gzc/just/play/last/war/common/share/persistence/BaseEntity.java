package com.gzc.just.play.last.war.common.share.persistence;

import java.io.Serializable;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

/**
 * 实体基类
 * 包含所有实体的公共字段
 */
@MappedSuperclass
public abstract class BaseEntity implements Serializable {

    /**
     * 主键
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    protected Long id;

    /**
     * 创建时间
     */
    @Column(name = "create_time", nullable = false)
    protected Long createTime;

    /**
     * 更新时间
     */
    @Column(name = "update_time")
    protected Long updateTime;

    /**
     * 创建人 ID
     */
    @Column(name = "creator_id")
    protected Long creatorId;

    /**
     * 更新人 ID
     */
    @Column(name = "updater_id")
    protected Long updaterId;

    /**
     * 是否已删除（软删除标记）
     */
    @Column(name = "deleted")
    protected Boolean deleted = false;

    /**
     * 版本号（用于乐观锁）
     */
    @Version
    protected Long version;

    /**
     * 实体类型标识
     */
    @Transient
    private String entityType;

    /**
     * 实体名称
     */
    @Transient
    private String entityName;

    // Getter 与 Setter 方法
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
     * JPA 生命周期回调 - 保存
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
     * JPA 生命周期回调 - 更新
     */
    @PreUpdate
    protected void onUpdate() {
        updateTime = System.currentTimeMillis();
    }

    /**
     * 获取实体类型
     */
    public String getEntityType() {
        if (entityType == null) {
            entityType = this.getClass().getSimpleName();
        }
        return entityType;
    }

    /**
     * 获取实体名称
     */
    public String getEntityName() {
        if (entityName == null) {
            entityName = this.getClass().getSimpleName();
        }
        return entityName;
    }

    /**
     * 软删除
     */
    public void softDelete() {
        this.deleted = true;
        this.updateTime = System.currentTimeMillis();
    }

    /**
     * 恢复（取消软删除）
     */
    public void restore() {
        this.deleted = false;
        this.updateTime = System.currentTimeMillis();
    }

    /**
     * 判断是否已删除
     */
    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    /**
     * 以 Date 对象形式获取创建时间
     */
    public Date getCreateDate() {
        return createTime != null ? new Date(createTime) : null;
    }

    /**
     * 以 Date 对象形式获取更新时间
     */
    public Date getUpdateDate() {
        return updateTime != null ? new Date(updateTime) : null;
    }
}
