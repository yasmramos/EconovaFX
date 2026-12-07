package com.econovafx.modules.core.service;

import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.model.AuditLog;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.inventory.model.InventoryCategory;
import com.econovafx.modules.inventory.model.InventoryItem;
import com.econovafx.modules.inventory.model.InventoryMovement;
import com.econovafx.modules.inventory.model.Warehouse;
import com.econovafx.modules.inventory.repository.InventoryCategoryRepository;
import com.econovafx.modules.inventory.repository.InventoryItemRepository;
import com.econovafx.modules.inventory.repository.InventoryMovementRepository;
import com.econovafx.modules.inventory.repository.WarehouseRepository;
import com.econovafx.modules.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceCrudTest {

    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private InventoryCategoryRepository categoryRepository;
    @Mock
    private InventoryMovementRepository movementRepository;
    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private TransactionService transactionService;
    @Mock
    private AuditService auditService;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(itemRepository, categoryRepository, movementRepository,
                warehouseRepository, transactionService, auditService);
    }

    @Test
    void updatesAndDeletesAnEmptyCategory() {
        InventoryCategory category = category(1L, "CAT001", "Productos");
        when(categoryRepository.existsByCodeExclude("CAT001", 1L)).thenReturn(false);

        assertSame(category, service.updateCategory(category));
        verify(categoryRepository).update(category);

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(itemRepository.findByCategory(category)).thenReturn(List.of());

        service.deleteCategory(1L);

        verify(categoryRepository).deleteById(1L);
    }

    @Test
    void updateCategoryRejectsMissingIdAndDuplicateCode() {
        InventoryCategory withoutId = category(null, "CAT001", "Productos");
        assertThrows(IllegalArgumentException.class, () -> service.updateCategory(withoutId));

        InventoryCategory duplicate = category(1L, "CAT001", "Productos");
        when(categoryRepository.existsByCodeExclude("CAT001", 1L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.updateCategory(duplicate));
    }

    @Test
    void categoryQueriesDelegateToTheRepository() {
        when(categoryRepository.findAllActive()).thenReturn(List.of(category(1L, "CAT001", "Productos")));
        when(categoryRepository.findRootCategories()).thenReturn(List.of(category(2L, "CAT002", "Raiz")));

        assertEquals(1, service.getAllCategories().size());
        assertEquals(1, service.getRootCategories().size());
    }

    @Test
    void deletesItemsLogicallyAndListsActiveItems() {
        InventoryItem item = item(1L);
        when(itemRepository.findById(1L)).thenReturn(Optional.of(item));

        service.deleteItem(1L, user());

        assertFalse(item.isActive());
        verify(itemRepository).update(item);

        when(itemRepository.findAllActive()).thenReturn(List.of(item));
        assertEquals(List.of(item), service.getAllItems());
        assertThrows(IllegalArgumentException.class, () -> service.deleteItem(99L, user()));
    }

    @Test
    void startsAndCompletesInitialLoadWithAnAdjustment() {
        InventoryItem item = item(1L);
        item.setCurrentStock(new BigDecimal("5"));
        item.setInitialPhysicalCount(new BigDecimal("20"));
        Warehouse warehouse = warehouse(1L);
        User user = user();

        service.startInitialLoad(item, new BigDecimal("20"), user);
        assertTrue(item.isInitialLoadInProgress());
        assertEquals(0, new BigDecimal("20").compareTo(item.getInitialPhysicalCount()));

        service.completeInitialLoad(item, warehouse, user);

        assertFalse(item.isInitialLoadInProgress());
        assertEquals(0, new BigDecimal("20").compareTo(item.getCurrentStock()));
        verify(movementRepository).save(any(InventoryMovement.class));
        verify(itemRepository).updateStock(1L, new BigDecimal("15"));
        verify(auditService, atLeast(2)).logWithValues(eq("tester"), eq(AuditLog.OperationType.UPDATE),
                eq("InventoryItem"), eq(1L), anyString(), isNull(), anyString());
    }

    @Test
    void completeInitialLoadWithoutDifferenceDoesNotCreateAMovement() {
        InventoryItem item = item(1L);
        item.setCurrentStock(new BigDecimal("8"));
        item.setInitialPhysicalCount(new BigDecimal("8"));
        item.setInitialLoadInProgress(true);

        service.completeInitialLoad(item, warehouse(1L), user());

        verify(movementRepository, never()).save(any());
        verify(itemRepository, never()).updateStock(anyLong(), any());
        assertFalse(item.isInitialLoadInProgress());
    }

    @Test
    void completeInitialLoadRequiresAnInProgressLoad() {
        assertThrows(IllegalStateException.class,
                () -> service.completeInitialLoad(item(1L), warehouse(1L), user()));
        assertThrows(IllegalStateException.class,
                () -> service.startInitialLoad(inProgressItem(), BigDecimal.TEN, user()));
    }

    @Test
    void postsMovementToSubledgerOnce() {
        InventoryMovement movement = movement(1L);
        movement.setDifferenceQuantity(BigDecimal.ZERO);
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement));

        service.postMovementToSubledger(1L, user());

        assertTrue(movement.isPostedToSubledger());
        verify(movementRepository).save(movement);

        assertThrows(IllegalStateException.class, () -> service.postMovementToSubledger(1L, user()));
        assertThrows(IllegalArgumentException.class, () -> service.postMovementToSubledger(2L, user()));
    }

    @Test
    void rejectsMovementWithPendingDifference() {
        InventoryMovement movement = movement(1L);
        movement.setDifferenceQuantity(new BigDecimal("2"));
        when(movementRepository.findById(1L)).thenReturn(Optional.of(movement));

        assertThrows(IllegalStateException.class, () -> service.postMovementToSubledger(1L, user()));
    }

    @Test
    void registersPositiveAndNegativeAdjustments() {
        InventoryItem item = item(1L);
        Warehouse warehouse = warehouse(1L);

        InventoryMovement decrease = service.registerAdjustment(
                item, warehouse, new BigDecimal("-5"), "ADJ-1", "Merma", user());
        assertEquals(InventoryMovement.MovementType.ADJUSTMENT, decrease.getType());
        assertEquals(0, new BigDecimal("5").compareTo(decrease.getQuantity()));
        verify(itemRepository).updateStock(1L, new BigDecimal("-5"));

        assertThrows(IllegalArgumentException.class, () -> service.registerAdjustment(
                item, warehouse, BigDecimal.ZERO, "ADJ-2", "Sin cantidad", user()));
        assertThrows(IllegalArgumentException.class, () -> service.registerAdjustment(
                item, warehouse, BigDecimal.ONE, " ", "Sin documento", user()));
    }

    @Test
    void updatesWarehouseAndRejectsInvalidOnes() {
        Warehouse warehouse = warehouse(1L);
        when(warehouseRepository.existsByCodeExclude("WH001", 1L)).thenReturn(false);

        assertSame(warehouse, service.updateWarehouse(warehouse));
        verify(warehouseRepository).update(warehouse);

        Warehouse duplicate = warehouse(2L);
        when(warehouseRepository.existsByCodeExclude("WH001", 2L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.updateWarehouse(duplicate));

        Warehouse withoutId = warehouse(null);
        withoutId.setCode(" ");
        assertThrows(IllegalArgumentException.class, () -> service.updateWarehouse(withoutId));
    }

    @Test
    void movementQueriesDelegateToTheRepository() {
        when(movementRepository.findAll()).thenReturn(List.of(movement(1L)));
        when(movementRepository.findByDateRange(any(), any())).thenReturn(List.of(movement(2L)));

        assertEquals(1, service.getAllMovements().size());
        assertEquals(1, service.getMovementsByDateRange(
                java.time.LocalDateTime.now().minusDays(1), java.time.LocalDateTime.now()).size());
    }

    private InventoryCategory category(Long id, String code, String name) {
        InventoryCategory category = new InventoryCategory();
        category.setId(id);
        category.setCode(code);
        category.setName(name);
        return category;
    }

    private InventoryItem item(Long id) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setCode("PROD001");
        item.setName("Producto");
        item.setUnitCost(new BigDecimal("10.00"));
        item.setSalePrice(new BigDecimal("15.00"));
        item.setCurrentStock(new BigDecimal("5"));
        item.setCategory(category(1L, "CAT001", "Productos"));
        return item;
    }

    private InventoryItem inProgressItem() {
        InventoryItem item = item(1L);
        item.setInitialLoadInProgress(true);
        return item;
    }

    private Warehouse warehouse(Long id) {
        Warehouse warehouse = new Warehouse();
        warehouse.setId(id);
        warehouse.setCode("WH001");
        warehouse.setName("Almacen");
        return warehouse;
    }

    private InventoryMovement movement(Long id) {
        InventoryMovement movement = new InventoryMovement();
        movement.setId(id);
        movement.setDocumentNumber("MOV-" + id);
        movement.setDifferenceQuantity(BigDecimal.ZERO);
        return movement;
    }

    private User user() {
        User user = new User();
        user.setId(1L);
        user.setUsername("tester");
        return user;
    }
}
