package com.gzc.just.play.last.war.centralserver.inventory.model;

import lombok.Data;
import jakarta.persistence.*;

@Data
@Entity
@Table(name = "item_stack")
public class ItemStack {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "inventory_id", nullable = false)
    private Long inventoryId;
    
    @Column(name = "item_id", nullable = false)
    private Long itemId;
    
    @Column(nullable = false)
    private Integer quantity;
    
    @Column(name = "create_time", nullable = false)
    private Long createTime;
    
    @Transient
    private Item item;
    
    public Integer getQuantity() {
        return quantity;
    }
    
    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
