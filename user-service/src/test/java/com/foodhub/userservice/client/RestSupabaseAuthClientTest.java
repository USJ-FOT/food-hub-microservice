package com.foodhub.userservice.client;

import com.foodhub.userservice.config.SupabaseProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RestSupabaseAuthClientTest {

    @Test
    void opaqueSecretKeyUsesApikeyHeaderWithoutBearerAuthorization() throws Exception {
        AtomicReference<String> seenApiKey = new AtomicReference<>();
        AtomicReference<String> seenAuthHeader = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/auth/v1/admin/users/supa-1", exchange -> {
            seenApiKey.set(exchange.getRequestHeaders().getFirst("apikey"));
            seenAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        try {
            SupabaseProperties props = new SupabaseProperties();
            props.setProjectUrl("http://127.0.0.1:" + server.getAddress().getPort());
            props.setServiceRoleKey("sb_secret_opaque_key_123");

            RestSupabaseAuthClient client = new RestSupabaseAuthClient(props);
            client.updateUserAppMetadata("supa-1", Map.of("roles", List.of("ADMIN")));

            assertThat(seenApiKey.get()).isEqualTo("sb_secret_opaque_key_123");
            assertThat(seenAuthHeader.get()).isNull();

            seenApiKey.set(null);
            seenAuthHeader.set(null);
            props.setServiceRoleKey("eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoic2VydmljZV9yb2xlIn0.sig");
            client.updateUserAppMetadata("supa-1", Map.of("roles", List.of("ADMIN")));

            assertThat(seenApiKey.get()).isEqualTo("eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoic2VydmljZV9yb2xlIn0.sig");
            assertThat(seenAuthHeader.get()).isEqualTo("Bearer eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoic2VydmljZV9yb2xlIn0.sig");
        } finally {
            server.stop(0);
        }
    }
}
