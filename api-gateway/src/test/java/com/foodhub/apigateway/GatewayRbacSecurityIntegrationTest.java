package com.foodhub.apigateway;

import com.foodhub.apigateway.filter.UserContextHeaderFilter;
import com.foodhub.apigateway.security.GatewayJwtTestHelper;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRbacSecurityIntegrationTest {

    private static HttpServer downstreamStub;
    private static int stubPort;
    private static ECKey stubEcKey;
    private static final AtomicReference<String> lastSeenUserId = new AtomicReference<>();
    private static final AtomicReference<String> lastSeenUserEmail = new AtomicReference<>();
    private static final AtomicReference<String> lastSeenUserRoles = new AtomicReference<>();
    private static final AtomicReference<String> lastSeenAuthProvider = new AtomicReference<>();
    private static final AtomicReference<String> lastSeenInternalKey = new AtomicReference<>();

    @LocalServerPort
    private int gatewayPort;

    @BeforeAll
    static void startStubServer() throws Exception {
        stubEcKey = new ECKeyGenerator(Curve.P_256).keyID("gateway-test-ec-1").generate();
        byte[] jwkSetJson = new JWKSet(List.of(stubEcKey.toPublicJWK()))
                .toString()
                .getBytes(StandardCharsets.UTF_8);

        downstreamStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubPort = downstreamStub.getAddress().getPort();

        downstreamStub.createContext("/auth/v1/.well-known/jwks.json", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwkSetJson.length);
            exchange.getResponseBody().write(jwkSetJson);
            exchange.close();
        });

        downstreamStub.createContext("/api/users/internal/jwt-config", exchange -> {
            String key = exchange.getRequestHeaders().getFirst("X-Gateway-Internal-Key");
            if (!"test-gateway-internal-key".equals(key)) {
                exchange.sendResponseHeaders(403, -1);
                exchange.close();
                return;
            }
            byte[] payload = ("{\"jwksUri\":\"http://127.0.0.1:" + stubPort + "/auth/v1/.well-known/jwks.json\",\"issuer\":null}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            exchange.getResponseBody().write(payload);
            exchange.close();
        });

        downstreamStub.createContext("/api/users/internal/roles", exchange -> {
            String key = exchange.getRequestHeaders().getFirst("X-Gateway-Internal-Key");
            if (!"test-gateway-internal-key".equals(key)) {
                exchange.sendResponseHeaders(403, -1);
                exchange.close();
                return;
            }
            String query = exchange.getRequestURI().getRawQuery();
            String payloadText = null;
            if (query != null && query.contains("supabaseUserId=fallback-kitchen-sub")) {
                payloadText = """
                        {"userId":"u-1","supabaseUserId":"fallback-kitchen-sub","email":"chef@foodhub.com","status":"ACTIVE","roles":["KITCHEN_STAFF"]}
                        """;
            } else if (query != null && query.contains("supabaseUserId=stale-jwt-admin-sub")) {
                payloadText = """
                        {"userId":"u-2","supabaseUserId":"stale-jwt-admin-sub","email":"admin@foodhub.com","status":"ACTIVE","roles":["CUSTOMER","ADMIN"]}
                        """;
            } else if (query != null && query.contains("supabaseUserId=suspended-sub")) {
                payloadText = """
                        {"userId":"u-3","supabaseUserId":"suspended-sub","email":"suspended@foodhub.com","status":"SUSPENDED","roles":["ADMIN"]}
                        """;
            }
            if (payloadText == null) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            byte[] payload = payloadText.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, payload.length);
            exchange.getResponseBody().write(payload);
            exchange.close();
        });

        downstreamStub.createContext("/", exchange -> {
            lastSeenUserId.set(exchange.getRequestHeaders().getFirst(UserContextHeaderFilter.HEADER_USER_ID));
            lastSeenUserEmail.set(exchange.getRequestHeaders().getFirst(UserContextHeaderFilter.HEADER_USER_EMAIL));
            lastSeenUserRoles.set(exchange.getRequestHeaders().getFirst(UserContextHeaderFilter.HEADER_USER_ROLES));
            lastSeenAuthProvider.set(exchange.getRequestHeaders().getFirst(UserContextHeaderFilter.HEADER_AUTH_PROVIDER));
            lastSeenInternalKey.set(exchange.getRequestHeaders().getFirst(UserContextHeaderFilter.HEADER_INTERNAL_KEY));

            byte[] response = ("{\"proxied\":true,\"path\":\"" + exchange.getRequestURI().getPath() + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });

        downstreamStub.start();
    }

    @AfterAll
    static void stopStubServer() {
        if (downstreamStub != null) {
            downstreamStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerDynamicProperties(DynamicPropertyRegistry registry) {
        String stubUrl = "http://127.0.0.1:" + stubPort;
        registry.add("USER_SERVICE_URL", () -> stubUrl);
        registry.add("MENU_SERVICE_URL", () -> stubUrl);
        registry.add("ORDER_SERVICE_URL", () -> stubUrl);
        registry.add("PAYMENT_SERVICE_URL", () -> stubUrl);
        registry.add("KITCHEN_SERVICE_URL", () -> stubUrl);
        registry.add("FULFILMENT_SERVICE_URL", () -> stubUrl);

        registry.add("security.jwt.secret", () -> GatewayJwtTestHelper.TEST_SECRET);
        registry.add("security.jwt.user-service-url", () -> stubUrl);
        registry.add("security.jwt.internal-api-key", () -> "test-gateway-internal-key");
        registry.add("security.jwt.role-fallback-enabled", () -> "true");
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + gatewayPort)
                .build();
    }

    @Test
    void publicEndpointsDoNotRequireJwt() {
        client().get().uri("/api/menu-items")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.proxied").isEqualTo(true);

        client().post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"a@b.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/v1/payments/webhook/stripe")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();

        client().get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void protectedRoutesWithoutJwtReturnJson401() {
        client().post().uri("/api/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.path").isEqualTo("/api/orders");
    }

    @Test
    void enforcesRoleBasedAccessControlAcrossServices() {
        String customerToken = GatewayJwtTestHelper.signHs256("cust-1", "cust@foodhub.com", List.of("CUSTOMER"), 300);
        String kitchenToken = GatewayJwtTestHelper.signHs256("kitch-1", "chef@foodhub.com", List.of("KITCHEN_STAFF"), 300);
        String deliveryToken = GatewayJwtTestHelper.signHs256("deliv-1", "rider@foodhub.com", List.of("DELIVERY_STAFF"), 300);
        String managerToken = GatewayJwtTestHelper.signHs256("mgr-1", "mgr@foodhub.com", List.of("RESTAURANT_MANAGER"), 300);
        String adminToken = GatewayJwtTestHelper.signHs256("adm-1", "admin@foodhub.com", List.of("ADMIN"), 300);

        // Customer allowed vs denied
        client().post().uri("/api/orders")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/menu-items")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.status").isEqualTo(403);

        client().get().uri("/api/orders")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();

        // Kitchen allowed vs denied
        client().patch().uri("/api/kitchen/tickets/123/status")
                .header("Authorization", "Bearer " + kitchenToken)
                .exchange()
                .expectStatus().isOk();

        client().patch().uri("/api/fulfilment/orders/123/assign")
                .header("Authorization", "Bearer " + kitchenToken)
                .exchange()
                .expectStatus().isForbidden();

        // Delivery allowed vs denied
        client().patch().uri("/api/fulfilment/orders/123/status")
                .header("Authorization", "Bearer " + deliveryToken)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/v1/payments/123/refund")
                .header("Authorization", "Bearer " + deliveryToken)
                .exchange()
                .expectStatus().isForbidden();

        // Restaurant manager allowed vs denied
        client().post().uri("/api/menu-items")
                .header("Authorization", "Bearer " + managerToken)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/users/u-1/roles")
                .header("Authorization", "Bearer " + managerToken)
                .exchange()
                .expectStatus().isForbidden();

        // Admin allowed on user role management, but internal endpoint remains blocked externally
        client().post().uri("/api/users/u-1/roles")
                .header("Authorization", "Bearer " + adminToken)
                .exchange()
                .expectStatus().isOk();

        client().get().uri("/api/users/internal/roles?email=cust@foodhub.com")
                .header("Authorization", "Bearer " + adminToken)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void stripsSpoofedClientHeadersAndForwardsVerifiedUserContext() {
        String customerToken = GatewayJwtTestHelper.signHs256(
                "verified-user-uuid", "verified@foodhub.com", List.of("CUSTOMER"), 300);

        client().post().uri("/api/orders")
                .header("Authorization", "Bearer " + customerToken)
                .header(UserContextHeaderFilter.HEADER_USER_ID, "spoofed-admin-id")
                .header(UserContextHeaderFilter.HEADER_USER_ROLES, "ADMIN")
                .header(UserContextHeaderFilter.HEADER_INTERNAL_KEY, "spoofed-internal-key")
                .exchange()
                .expectStatus().isOk();

        assertThat(lastSeenUserId.get()).isEqualTo("verified-user-uuid");
        assertThat(lastSeenUserEmail.get()).isEqualTo("verified@foodhub.com");
        assertThat(lastSeenUserRoles.get()).isEqualTo("CUSTOMER");
        assertThat(lastSeenAuthProvider.get()).isEqualTo("supabase");
        assertThat(lastSeenInternalKey.get()).isNull();
    }

    @Test
    void resolvesRolesFromUserServiceFallbackWhenAbsentInJwtClaims() {
        String tokenWithoutAppRoles = GatewayJwtTestHelper.signHs256(
                "fallback-kitchen-sub", "chef@foodhub.com", null, 300);

        client().patch().uri("/api/kitchen/tickets/999/status")
                .header("Authorization", "Bearer " + tokenWithoutAppRoles)
                .exchange()
                .expectStatus().isOk();

        assertThat(lastSeenUserRoles.get()).isEqualTo("KITCHEN_STAFF");
    }

    @Test
    void validatesAsymmetricEs256JwtUsingUserServiceConfigFallbackAndRejectsMalformedJwtWith401() throws Exception {
        String es256CustomerToken = GatewayJwtTestHelper.signEs256(
                stubEcKey, "ec-cust-1", "ec-cust@foodhub.com", List.of("CUSTOMER"));

        client().get().uri("/api/auth/me")
                .header("Authorization", "Bearer " + es256CustomerToken)
                .exchange()
                .expectStatus().isOk();

        client().get().uri("/api/orders/customer")
                .header("Authorization", "Bearer " + es256CustomerToken)
                .exchange()
                .expectStatus().isOk();

        client().get().uri("/api/auth/me")
                .header("Authorization", "Bearer malformed-token")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.path").isEqualTo("/api/auth/me");
    }

    @Test
    void authoritativeUserServiceRolesOverrideStaleJwtClaimsAndDenySuspendedUsers() {
        String staleJwtWithOnlyCustomer = GatewayJwtTestHelper.signHs256(
                "stale-jwt-admin-sub", "admin@foodhub.com", List.of("CUSTOMER"), 300);

        client().get().uri("/api/users")
                .header("Authorization", "Bearer " + staleJwtWithOnlyCustomer)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/users/u-2/roles")
                .header("Authorization", "Bearer " + staleJwtWithOnlyCustomer)
                .exchange()
                .expectStatus().isOk();

        client().put().uri("/api/categories/cat-1")
                .header("Authorization", "Bearer " + staleJwtWithOnlyCustomer)
                .exchange()
                .expectStatus().isOk();

        assertThat(lastSeenUserRoles.get()).contains("ADMIN");

        String suspendedAdminToken = GatewayJwtTestHelper.signHs256(
                "suspended-sub", "suspended@foodhub.com", List.of("ADMIN"), 300);

        client().get().uri("/api/users")
                .header("Authorization", "Bearer " + suspendedAdminToken)
                .exchange()
                .expectStatus().isForbidden();
    }
}
