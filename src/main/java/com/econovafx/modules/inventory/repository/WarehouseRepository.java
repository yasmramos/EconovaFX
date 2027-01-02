package com.econovafx.modules.inventory.repository;

import com.econovafx.modules.inventory.model.Warehouse;
import io.ebean.Database;
import io.avaje.inject.Component;

import java.util.List;
import java.util.Optional;

/**
 * Repository for warehouses.
 */
@Component
public class WarehouseRepository {

    private final Database database;

    public WarehouseRepository(Database database) {
        this.database = database;
    }

    /**
     * Stores a warehouse.
     */
    public void save(Warehouse warehouse) {
        database.save(warehouse);
    }

    /**
     * Updates an existing warehouse.
     */
    public void update(Warehouse warehouse) {
        database.update(warehouse);
    }

    /**
     * Deletes a warehouse by id.
     */
    public void deleteById(Long id) {
        database.delete(Warehouse.class, id);
    }

    /**
     * Finds a warehouse by id.
     */
    public Optional<Warehouse> findById(Long id) {
        return Optional.ofNullable(database.find(Warehouse.class, id));
    }

    /**
     * Finds a warehouse by code.
     */
    public Optional<Warehouse> findByCode(String code) {
        return database.find(Warehouse.class)
                .where()
                .eq("code", code)
                .findOneOrEmpty();
    }

    /**
     * Returns every active warehouse.
     */
    public List<Warehouse> findAllActive() {
        return database.find(Warehouse.class)
                .where()
                .eq("active", true)
                .orderBy("name")
                .findList();
    }

    /**
     * Returns every warehouse, active or not.
     */
    public List<Warehouse> findAll() {
        return database.find(Warehouse.class)
                .orderBy("name")
                .findList();
    }

    /**
     * Returns every warehouse, active or not. Alias kept for compatibility.
     */
    public List<Warehouse> findAllActiveAndInactive() {
        return findAll();
    }

    /**
     * Finds warehouses whose name contains the text.
     */
    public List<Warehouse> findByNameContaining(String name) {
        return database.find(Warehouse.class)
                .where()
                .ilike("name", "%" + name + "%")
                .eq("active", true)
                .orderBy("name")
                .findList();
    }

    /**
     * Cuenta el total de almacenes activos.
     */
    public int countActive() {
        return database.find(Warehouse.class)
                .where()
                .eq("active", true)
                .findCount();
    }

    /**
     * Checks whether the code is taken by another warehouse.
     */
    public boolean existsByCodeExclude(String code, Long excludeId) {
        var query = database.find(Warehouse.class)
                .where()
                .eq("code", code);
        
        if (excludeId != null) {
            query.ne("id", excludeId);
        }
        
        return query.exists();
    }

    /**
     * Returns the warehouses managed by a user.
     */
    public List<Warehouse> findByManager(Long userId) {
        return database.find(Warehouse.class)
                .where()
                .eq("managerId", userId)
                .eq("active", true)
                .orderBy("name")
                .findList();
    }
}
