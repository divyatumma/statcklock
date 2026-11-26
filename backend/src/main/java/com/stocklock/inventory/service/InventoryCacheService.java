package com.stocklock.inventory.service;

import com.stocklock.inventory.dto.InventoryDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Cache-aside for inventory summaries.
 * Short TTL because inventory changes frequently.
 * Never used as the authority for reservation decisions.
 */
@Service
public class InventoryCacheService {

    private static final Logger log = LoggerFactory.getLogger(InventoryCacheService.class);
    private static final String KEY_PREFIX = "stocklock:inventory:";

    private final RedisTemplate<String, Object> redisTemplate;
    private final Duration ttl;

    public InventoryCacheService(RedisTemplate<String, Object> redisTemplate,
                                  @Value("${stocklock.cache.inventory-ttl-seconds:30}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    public InventoryDto getCachedInventory(Long productId) {
        try {
            Object cached = redisTemplate.opsForValue().get(KEY_PREFIX + productId);
            if (cached instanceof InventoryDto dto) {
                log.debug("Cache hit for inventory of product {}", productId);
                return dto;
            }
        } catch (Exception e) {
            log.warn("Redis read failed for inventory {}, falling back to DB", productId, e);
        }
        return null;
    }

    public void cacheInventory(InventoryDto inventory) {
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + inventory.productId(), inventory, ttl);
        } catch (Exception e) {
            log.warn("Redis write failed for inventory {}", inventory.productId(), e);
        }
    }

    public void evictInventory(Long productId) {
        try {
            redisTemplate.delete(KEY_PREFIX + productId);
        } catch (Exception e) {
            log.warn("Redis evict failed for inventory {}", productId, e);
        }
    }
}
