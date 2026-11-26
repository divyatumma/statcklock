package com.stocklock.reservation;

import com.stocklock.auth.entity.User;
import com.stocklock.auth.repository.UserRepository;
import com.stocklock.auth.dto.AuthResponse;
import com.stocklock.auth.dto.LoginRequest;
import com.stocklock.auth.dto.RegisterRequest;
import com.stocklock.auth.service.AuthService;
import com.stocklock.auth.security.JwtService;
import com.stocklock.auth.security.AuthenticatedUser;
import com.stocklock.common.exception.DuplicateIdempotencyKeyException;
import com.stocklock.common.exception.UnauthorizedAccessException;
import com.stocklock.inventory.entity.Inventory;
import com.stocklock.inventory.dto.InventoryDto;
import com.stocklock.inventory.repository.InventoryRepository;
import com.stocklock.inventory.service.InventoryService;
import com.stocklock.product.entity.Product;
import com.stocklock.product.repository.ProductRepository;
import com.stocklock.reservation.dto.CreateReservationRequest;
import com.stocklock.reservation.dto.ReservationDto;
import com.stocklock.reservation.entity.Reservation;
import com.stocklock.reservation.entity.ReservationStatus;
import com.stocklock.reservation.repository.ReservationRepository;
import com.stocklock.reservation.service.ReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("dev")
class ReservationConcurrencyIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("stocklock.jwt.secret", () -> "integration-test-secret-with-at-least-32-bytes");
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> "1");
        registry.add("spring.data.redis.timeout", () -> "100ms");
        registry.add("spring.data.redis.connect-timeout", () -> "100ms");
    }

    @Autowired private ReservationService reservationService;
    @Autowired private AuthService authService;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private InventoryService inventoryService;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private MockMvc mockMvc;

    private Product product;
    private List<User> users;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setSku("IT-" + java.util.UUID.randomUUID());
        product.setName("Integration test product");
        product.setPrice(new BigDecimal("10.00"));
        product.setActive(true);
        product = productRepository.saveAndFlush(product);

        Inventory inventory = new Inventory();
        inventory.setProduct(product);
        inventory.setTotalQuantity(10);
        inventory.setAvailableQuantity(10);
        inventory.setReservedQuantity(0);
        inventory.setSoldQuantity(0);
        inventoryRepository.saveAndFlush(inventory);

        users = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            User user = new User();
            user.setUsername("res-it-" + java.util.UUID.randomUUID());
            user.setEmail(user.getUsername() + "@stocklock.test");
            user.setPasswordHash("not-used-by-service");
            user.setRole("USER");
            users.add(userRepository.saveAndFlush(user));
        }
    }

    @AfterEach
    void tearDown() {
        reservationRepository.deleteByProductId(product.getId());
        inventoryRepository.delete(inventoryRepository.findByProductId(product.getId()).orElseThrow());
        productRepository.delete(product);
        userRepository.deleteAll(users);
    }

    @Test
    void concurrentRequestsNeverReserveMoreThanAvailableStock() throws Exception {
        int requests = users.size();
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch ready = new CountDownLatch(requests);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> attempts = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                final int attempt = i;
                attempts.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    String token = jwtService.generateToken(AuthenticatedUser.from(users.get(attempt)));
                    return mockMvc.perform(post("/api/v1/reservations")
                                    .header("Authorization", "Bearer " + token)
                                    .header("Idempotency-Key", "concurrent-" + attempt)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"productId\":" + product.getId() + ",\"quantity\":1}"))
                            .andReturn();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            long successful = 0;
            long insufficientStock = 0;
            for (Future<MvcResult> attempt : attempts) {
                var response = attempt.get(60, TimeUnit.SECONDS).getResponse();
                if (response.getStatus() == 201) {
                    successful++;
                } else if (response.getStatus() == 409
                        && response.getContentAsString().contains("Insufficient stock")) {
                    insufficientStock++;
                } else {
                    throw new AssertionError("Unexpected reservation response: HTTP "
                            + response.getStatus() + " " + response.getContentAsString());
                }
            }

            Inventory finalInventory = inventoryRepository.findByProductId(product.getId()).orElseThrow();
            assertThat(successful).isEqualTo(10);
            assertThat(insufficientStock).isEqualTo(90);
            assertThat(finalInventory.getAvailableQuantity()).isGreaterThanOrEqualTo(0);
            assertThat(finalInventory.getAvailableQuantity()).isZero();
            assertThat(finalInventory.getTotalQuantity()).isGreaterThanOrEqualTo(0);
            assertThat(finalInventory.getReservedQuantity()).isEqualTo(10);
            assertThat(finalInventory.getReservedQuantity()).isGreaterThanOrEqualTo(0);
            assertThat(finalInventory.getSoldQuantity()).isGreaterThanOrEqualTo(0);
            assertThat(finalInventory.getTotalQuantity()).isEqualTo(
                    finalInventory.getAvailableQuantity() + finalInventory.getReservedQuantity()
                            + finalInventory.getSoldQuantity());
            assertThat(reservationRepository.countByProductId(product.getId())).isEqualTo(10);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void idempotencyAndLifecycleKeepInventoryBalanced() {
        Long userId = users.getFirst().getId();
        CreateReservationRequest firstRequest = new CreateReservationRequest(product.getId(), 2);
        ReservationDto created = reservationService.create(userId, firstRequest, "same-key");
        ReservationDto replay = reservationService.create(userId, firstRequest, "same-key");
        assertThat(replay.id()).isEqualTo(created.id());
        assertThatThrownBy(() -> reservationService.create(userId,
                new CreateReservationRequest(product.getId(), 3), "same-key"))
                .isInstanceOf(DuplicateIdempotencyKeyException.class);

        assertThat(reservationService.confirm(userId, created.id()).status())
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(inventoryRepository.findByProductId(product.getId()).orElseThrow().getSoldQuantity())
                .isEqualTo(2);

        ReservationDto cancelled = reservationService.create(userId,
                new CreateReservationRequest(product.getId(), 3), "cancel-key");
        assertThatThrownBy(() -> reservationService.cancel(users.get(1).getId(), cancelled.id()))
                .isInstanceOf(UnauthorizedAccessException.class);
        assertThat(reservationService.cancel(userId, cancelled.id()).status())
                .isEqualTo(ReservationStatus.CANCELLED);

        ReservationDto expiring = reservationService.create(userId,
                new CreateReservationRequest(product.getId(), 4), "expire-key");
        Reservation reservation = reservationRepository.findById(expiring.id()).orElseThrow();
        reservation.setExpiresAt(Instant.now().minusSeconds(1));
        reservationRepository.saveAndFlush(reservation);
        assertThat(reservationService.expireExpiredReservations()).isEqualTo(1);
        assertThat(reservationRepository.findById(expiring.id()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.EXPIRED);

        Inventory finalInventory = inventoryRepository.findByProductId(product.getId()).orElseThrow();
        assertThat(finalInventory.getTotalQuantity()).isEqualTo(
                finalInventory.getAvailableQuantity() + finalInventory.getReservedQuantity()
                        + finalInventory.getSoldQuantity());
        assertThat(finalInventory.getAvailableQuantity()).isEqualTo(8);
        assertThat(finalInventory.getReservedQuantity()).isZero();
        assertThat(finalInventory.getSoldQuantity()).isEqualTo(2);
    }

    @Test
    void registrationAndLoginIssueAValidUserToken() {
        String username = "auth-it-" + java.util.UUID.randomUUID();
        AuthResponse registered = authService.register(
                new RegisterRequest(username, username + "@stocklock.test", "integration-password"));
        User user = userRepository.findByUsername(username).orElseThrow();
        users.add(user);

        AuthResponse loggedIn = authService.login(new LoginRequest(username, "integration-password"));

        assertThat(registered.accessToken()).isNotBlank();
        assertThat(loggedIn.accessToken()).isNotBlank();
        assertThat(loggedIn.role()).isEqualTo("USER");
        assertThat(jwtService.extractUsername(loggedIn.accessToken())).isEqualTo(username);
    }

    @Test
    void reservationAndAdminEndpointsEnforceAuthenticationAndRole() throws Exception {
        mockMvc.perform(post("/api/v1/reservations")
                        .header("Idempotency-Key", "anonymous-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + product.getId() + ",\"quantity\":1}"))
                .andExpect(status().isUnauthorized());

        String username = "authz-it-" + java.util.UUID.randomUUID();
        AuthResponse response = authService.register(
                new RegisterRequest(username, username + "@stocklock.test", "integration-password"));
        users.add(userRepository.findByUsername(username).orElseThrow());
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + response.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"AUTHZ-" + java.util.UUID.randomUUID()
                                + "\",\"name\":\"Forbidden product\",\"price\":1.00}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void disabledUserCannotUsePreviouslyIssuedToken() throws Exception {
        String username = "disabled-it-" + java.util.UUID.randomUUID();
        AuthResponse response = authService.register(
                new RegisterRequest(username, username + "@stocklock.test", "integration-password"));
        User user = userRepository.findByUsername(username).orElseThrow();
        users.add(user);
        user.setEnabled(false);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/v1/reservations")
                        .header("Authorization", "Bearer " + response.accessToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void developmentCorsAllowsConfiguredReactOriginsAndApiHeaders() throws Exception {
        mockMvc.perform(options("/api/v1/reservations")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers",
                                "Authorization,Content-Type,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void inventoryReadsFallBackToPostgresWhenRedisIsUnavailable() {
        InventoryDto inventory = inventoryService.getInventory(product.getId());

        assertThat(inventory.productId()).isEqualTo(product.getId());
        assertThat(inventory.availableQuantity()).isEqualTo(10);
    }
}
