package com.gzc.just.play.last.war.centralserver.inventory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Data
@Entity
@Table(name = "item")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private String type;

    @Column(name = "max_stack", nullable = false)
    private Integer maxStack = 1;

    @Column(nullable = false)
    private Boolean stackable = false;

    @Column(nullable = false)
    private Boolean usable = false;

    @Column(nullable = false)
    private Boolean tradable = true;

    @Column(name = "sell_price")
    private Integer sellPrice = 0;

    @Column(name = "icon_id")
    private Integer iconId = 1;

    public boolean isStackable() {
        return stackable && maxStack > 1;
    }

    public boolean isUsable() {
        return usable;
    }

    public boolean isTradable() {
        return tradable;
    }
}
