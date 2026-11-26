package com.stocklock.product.service;

import com.stocklock.product.dto.ProductDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Cache-aside pattern for product data.
 * Redis is treated as a best-effort cache; failures fall back to the database.
 */
@Service
public class ProductCacheService {

    private static final Logger log = LoggerFactory.getLogger(ProductCacheService.class);
    private static final String KEY_PREFIX = "stocklock:product:";

    private final RedisTemplate<String, Object> redisTemplate;
    private final Duration ttl;

    public ProductCacheService(RedisTemplate<String, Object> redisTemplate,
                                @Value("${stocklock.cache.product-ttl-seconds:300}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    public ProductDto getCachedProduct(Long productId) {
        try {
            Object cached = redisTemplate.opsForValue().get(KEY_PREFIX + productId);
            if (cached instanceof ProductDto dto) {
                log.debug("Cache hit for product {}", productId);
                return dto;
            }
        } catch (Exception e) {
            log.warn("Redis read failed for product {}, falling back to DB", productId, e);
        }
        return null;
    }

    public void cacheProduct(ProductDto product) {
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + product.id(), product, ttl);
        } catch (Exception e) {
            log.warn("Redis write failed for product {}", product.id(), e);
        }
    }

    public void evictProduct(Long productId) {
        try {
            redisTemplate.delete(KEY_PREFIX + productId);
        } catch (Exception e) {
            log.warn("Redis evict failed for product {}", productId, e);
        }
    }
}
