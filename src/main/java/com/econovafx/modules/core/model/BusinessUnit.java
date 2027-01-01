package com.econovafx.modules.core.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Entity representing a Business Unit within a Company.
 * Used for multi-tenant systems where companies have multiple branches/units.
 */
@Entity
@Table(name = "business_units")
public class BusinessUnit extends BaseEntity {

    private String name;

    private String code;

    private String address;

    private String phone;

    private String email;

    /**
     * Parent company that owns this unit. Stored as a plain id because the
     * company row lives in the master database, not in the tenant database.
     */
    private Long companyId;

    /**
     * Unit status: ACTIVE, INACTIVE
     */
    private String status;

    // Constructors
    public BusinessUnit() {
    }

    public BusinessUnit(String name, String code, Long companyId) {
        this.name = name;
        this.code = code;
        this.companyId = companyId;
        this.status = "ACTIVE";
    }

    // Getters and Setters
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "BusinessUnit{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", code='" + code + '\'' +
                ", companyId=" + companyId +
                ", status='" + status + '\'' +
                '}';
    }
}
