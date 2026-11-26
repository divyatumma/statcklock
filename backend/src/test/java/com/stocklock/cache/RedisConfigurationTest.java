package com.stocklock.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stocklock.inventory.dto.InventoryDto;
import com.stocklock.product.dto.ProductDto;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RedisConfigurationTest {

    @Test
    @SuppressWarnings("unchecked")
    void valueSerializerRoundTripsCacheDtosIncludingInstants() {
        RedisTemplate<String, Object> template = new RedisConfiguration().redisTemplate(
                mock(RedisConnectionFactory.class), new ObjectMapper().findAndRegisterModules());
        template.afterPropertiesSet();
        RedisSerializer<Object> serializer = (RedisSerializer<Object>) template.getValueSerializer();

        ProductDto product = new ProductDto(1L, "SKU-1", "Keyboard", null,
                new BigDecimal("10.00"), null, true, Instant.now(), Instant.now());
        InventoryDto inventory = new InventoryDto(1L, 1L, "Keyboard", "SKU-1",
                10, 8, 2, 0, Instant.now());

        assertThat(serializer.deserialize(serializer.serialize(product))).isEqualTo(product);
        assertThat(serializer.deserialize(serializer.serialize(inventory))).isEqualTo(inventory);
    }
}
