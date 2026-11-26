package com.stocklock.inventory.controller;

import com.stocklock.common.dto.ApiResponse;
import com.stocklock.inventory.dto.AdjustInventoryRequest;
import com.stocklock.inventory.dto.InventoryDto;
import com.stocklock.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products/{productId}/inventory")
@Tag(name = "Inventory", description = "Inventory management")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @Operation(summary = "Get inventory for a product")
    public ResponseEntity<ApiResponse<InventoryDto>> getInventory(@PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.success(inventoryService.getInventory(productId)));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Adjust inventory (admin only)")
    public ResponseEntity<ApiResponse<InventoryDto>> adjustInventory(
            @PathVariable Long productId,
            @Valid @RequestBody AdjustInventoryRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Inventory adjusted", 
            inventoryService.adjustInventory(productId, request)));
    }
}
