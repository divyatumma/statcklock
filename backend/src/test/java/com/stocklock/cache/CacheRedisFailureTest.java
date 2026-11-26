package com.stocklock.cache;

import com.stocklock.inventory.dto.InventoryDto;
import com.stocklock.inventory.service.InventoryCacheService;
import com.stocklock.product.dto.ProductDto;
import com.stocklock.product.service.ProductCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CacheRedisFailureTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private InventoryCacheService inventoryCache;
    private ProductCacheService productCache;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        inventoryCache = new InventoryCacheService(redisTemplate, 30);
        productCache = new ProductCacheService(redisTemplate, 300);
    }

    @Test
    void redisReadFailuresFallBackToDatabase() {
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(valueOperations).get(anyString());

        assertThat(inventoryCache.getCachedInventory(1L)).isNull();
        assertThat(productCache.getCachedProduct(1L)).isNull();
    }

    @Test
    void redisWriteAndEvictionFailuresDoNotBreakCallers() {
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(valueOperations).set(anyString(), any(), any(Duration.class));
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(redisTemplate).delete(anyString());

        InventoryDto inventory = new InventoryDto(
                1L, 2L, "Keyboard", "SKU-1", 10, 8, 2, 0, Instant.now());
        ProductDto product = new ProductDto(
                2L, "SKU-1", "Keyboard", null, new BigDecimal("10.00"),
                null, true, Instant.now(), Instant.now());

        assertThatCode(() -> inventoryCache.cacheInventory(inventory)).doesNotThrowAnyException();
        assertThatCode(() -> inventoryCache.evictInventory(2L)).doesNotThrowAnyException();
        assertThatCode(() -> productCache.cacheProduct(product)).doesNotThrowAnyException();
        assertThatCode(() -> productCache.evictProduct(2L)).doesNotThrowAnyException();
    }
}
