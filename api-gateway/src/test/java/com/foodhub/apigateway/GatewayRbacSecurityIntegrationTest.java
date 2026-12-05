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
import java.util.Map;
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
            String payloadText = resolveStubRolesPayload(query);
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

    private static String resolveStubRolesPayload(String query) {
        if (query == null) {
            return null;
        }
        if (query.contains("supabaseUserId=cust-1")) {
            return """
                    {"userId":"u-cust","supabaseUserId":"cust-1","email":"cust@foodhub.com","status":"ACTIVE","roles":["CUSTOMER"]}
                    """;
        }
        if (query.contains("supabaseUserId=kitch-1")) {
            return """
                    {"userId":"u-kitch","supabaseUserId":"kitch-1","email":"chef@foodhub.com","status":"ACTIVE","roles":["KITCHEN_STAFF"]}
                    """;
        }
        if (query.contains("supabaseUserId=deliv-1")) {
            return """
                    {"userId":"u-deliv","supabaseUserId":"deliv-1","email":"rider@foodhub.com","status":"ACTIVE","roles":["DELIVERY_STAFF"]}
                    """;
        }
        if (query.contains("supabaseUserId=mgr-1")) {
            return """
                    {"userId":"u-mgr","supabaseUserId":"mgr-1","email":"mgr@foodhub.com","status":"ACTIVE","roles":["RESTAURANT_MANAGER"]}
                    """;
        }
        if (query.contains("supabaseUserId=adm-1")) {
            return """
                    {"userId":"u-adm","supabaseUserId":"adm-1","email":"admin@foodhub.com","status":"ACTIVE","roles":["ADMIN"]}
                    """;
        }
        if (query.contains("supabaseUserId=verified-user-uuid")) {
            return """
                    {"userId":"u-ver","supabaseUserId":"verified-user-uuid","email":"verified@foodhub.com","status":"ACTIVE","roles":["CUSTOMER"]}
                    """;
        }
        if (query.contains("supabaseUserId=ec-cust-1")) {
            return """
                    {"userId":"u-ec","supabaseUserId":"ec-cust-1","email":"ec-cust@foodhub.com","status":"ACTIVE","roles":["CUSTOMER"]}
                    """;
        }
        if (query.contains("supabaseUserId=suspended-sub")) {
            return """
                    {"userId":"u-susp","supabaseUserId":"suspended-sub","email":"suspended@foodhub.com","status":"SUSPENDED","roles":["ADMIN"]}
                    """;
        }
        return null;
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

        registry.add("security.jwt.user-service-url", () -> stubUrl);
        registry.add("security.jwt.internal-api-key", () -> "test-gateway-internal-key");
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
    void enforcesRoleBasedAccessControlAcrossServicesUsingUserServiceRoles() {
        String customerToken = GatewayJwtTestHelper.signEs256(stubEcKey, "cust-1", "cust@foodhub.com");
        String kitchenToken = GatewayJwtTestHelper.signEs256(stubEcKey, "kitch-1", "chef@foodhub.com");
        String deliveryToken = GatewayJwtTestHelper.signEs256(stubEcKey, "deliv-1", "rider@foodhub.com");
        String managerToken = GatewayJwtTestHelper.signEs256(stubEcKey, "mgr-1", "mgr@foodhub.com");
        String adminToken = GatewayJwtTestHelper.signEs256(stubEcKey, "adm-1", "admin@foodhub.com");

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

        client().patch().uri("/api/orders/123/status")
                .header("Authorization", "Bearer " + kitchenToken)
                .exchange()
                .expectStatus().isForbidden();

        client().patch().uri("/api/fulfilment/orders/123/assign")
                .header("Authorization", "Bearer " + kitchenToken)
                .exchange()
                .expectStatus().isForbidden();

        // Delivery allowed vs denied
        client().patch().uri("/api/fulfilment/orders/123/status")
                .header("Authorization", "Bearer " + deliveryToken)
                .exchange()
                .expectStatus().isOk();

        client().patch().uri("/api/orders/123/status")
                .header("Authorization", "Bearer " + deliveryToken)
                .exchange()
                .expectStatus().isForbidden();

        client().post().uri("/api/v1/payments/123/refund")
                .header("Authorization", "Bearer " + deliveryToken)
                .exchange()
                .expectStatus().isForbidden();

        // Restaurant manager allowed vs denied
        client().patch().uri("/api/orders/123/status")
                .header("Authorization", "Bearer " + managerToken)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/menu-items")
                .header("Authorization", "Bearer " + managerToken)
                .exchange()
                .expectStatus().isOk();

        client().post().uri("/api/users/u-1/roles")
                .header("Authorization", "Bearer " + managerToken)
                .exchange()
                .expectStatus().isForbidden();

        // Admin allowed on user role management & category updates, but internal endpoint remains blocked externally
        client().post().uri("/api/users/u-1/roles")
                .header("Authorization", "Bearer " + adminToken)
                .exchange()
                .expectStatus().isOk();

        client().put().uri("/api/categories/cat-1")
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
        String customerToken = GatewayJwtTestHelper.signEs256(
                stubEcKey, "verified-user-uuid", "verified@foodhub.com");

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
    void ignoresJwtRoleClaimsAndRejectsMalformedOrHmacTokensWith401AndSuspendedUsersWith403() {
        String es256CustomerToken = GatewayJwtTestHelper.signEs256(
                stubEcKey, "ec-cust-1", "ec-cust@foodhub.com");

        client().get().uri("/api/auth/me")
                .header("Authorization", "Bearer " + es256CustomerToken)
                .exchange()
                .expectStatus().isOk();

        client().get().uri("/api/orders/customer")
                .header("Authorization", "Bearer " + es256CustomerToken)
                .exchange()
                .expectStatus().isOk();

        // Unknown user claiming ADMIN via JWT app_metadata/user_metadata must still be denied
        String unprovisionedJwtWithSpoofedAdminClaim = GatewayJwtTestHelper.signEs256(
                stubEcKey,
                "unknown-sub",
                "unknown@foodhub.com",
                "authenticated",
                300,
                Map.of(
                        "app_metadata", Map.of("roles", List.of("ADMIN")),
                        "user_metadata", Map.of("roles", List.of("ADMIN")),
                        "role", "authenticated"
                )
        );
        client().get().uri("/api/users")
                .header("Authorization", "Bearer " + unprovisionedJwtWithSpoofedAdminClaim)
                .exchange()
                .expectStatus().isForbidden();

        // Suspended user is denied even if DB record has ADMIN role
        String suspendedToken = GatewayJwtTestHelper.signEs256(
                stubEcKey, "suspended-sub", "suspended@foodhub.com");
        client().get().uri("/api/users")
                .header("Authorization", "Bearer " + suspendedToken)
                .exchange()
                .expectStatus().isForbidden();

        // Malformed or legacy HMAC tokens fail with 401
        client().get().uri("/api/auth/me")
                .header("Authorization", "Bearer malformed-token")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.path").isEqualTo("/api/auth/me");

        String hmacToken = GatewayJwtTestHelper.signUnsupportedHs256("cust-1", "cust@foodhub.com");
        client().get().uri("/api/auth/me")
                .header("Authorization", "Bearer " + hmacToken)
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
