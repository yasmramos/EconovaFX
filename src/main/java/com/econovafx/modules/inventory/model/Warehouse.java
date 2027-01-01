package com.econovafx.modules.inventory.model;
import com.econovafx.modules.core.model.BaseEntity;

import jakarta.persistence.*;

/**
 * Entity representing a warehouse or inventory storage location.
 * Allows managing multiple physical locations.
 */
@Entity
@Table(name = "warehouses")
public class Warehouse extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(length = 200)
    private String location;

    /**
     * Warehouse manager. Stored as a plain id because users live in the master
     * database while warehouses belong to a tenant database.
     */
    private Long managerId;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private ValuationMethod valuationMethod = ValuationMethod.FIFO;

    @Column(nullable = false)
    private boolean active = true;

    // Getters and Setters
    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public Long getManagerId() {
        return managerId;
    }

    public void setManagerId(Long managerId) {
        this.managerId = managerId;
    }

    public ValuationMethod getValuationMethod() {
        return valuationMethod;
    }

    public void setValuationMethod(ValuationMethod valuationMethod) {
        this.valuationMethod = valuationMethod;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public String toString() {
        return "Warehouse{" +
                "id=" + id +
                ", code='" + code + '\'' +
                ", name='" + name + '\'' +
                ", valuationMethod=" + valuationMethod +
                '}';
    }
}
