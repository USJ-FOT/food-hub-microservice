package com.foodhub.userservice;

import com.foodhub.userservice.client.SupabaseAuthClient;
import com.foodhub.userservice.entity.RoleName;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.repository.UserRepository;
import com.foodhub.userservice.security.InternalApiKeyFilter;
import com.foodhub.userservice.service.EmailService;
import com.foodhub.userservice.service.UserRoleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class RoleAuthorizationIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserRoleService userRoleService;

    @MockitoBean
    private SupabaseAuthClient supabaseAuthClient;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;
    private User adminUser;
    private User customerUser;
    private String adminJwt;
    private String customerJwt;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        adminUser = new User();
        adminUser.setEmail("admin@foodhub.com");
        adminUser.setSupabaseUserId(UUID.randomUUID().toString());
        adminUser.setFirstName("Admin");
        adminUser.setLastName("One");
        adminUser.setPasswordHash("hashed");
        adminUser = userRepository.save(adminUser);
        userRoleService.assignRole(adminUser.getId().toString(), RoleName.ADMIN);

        customerUser = new User();
        customerUser.setEmail("customer@foodhub.com");
        customerUser.setSupabaseUserId(UUID.randomUUID().toString());
        customerUser.setFirstName("Customer");
        customerUser.setLastName("One");
        customerUser.setPasswordHash("hashed");
        customerUser = userRepository.save(customerUser);
        userRoleService.assignRole(customerUser.getId().toString(), RoleName.CUSTOMER);

        adminJwt = JwtTestHelper.createSupabaseToken(
                adminUser.getSupabaseUserId(), adminUser.getEmail(), List.of("ADMIN"));
        customerJwt = JwtTestHelper.createSupabaseToken(
                customerUser.getSupabaseUserId(), customerUser.getEmail(), List.of("CUSTOMER"));
    }

    @Test
    void adminCanManageRolesAndCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/roles")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItems("CUSTOMER", "KITCHEN_STAFF", "DELIVERY_STAFF", "RESTAURANT_MANAGER", "ADMIN")));

        mockMvc.perform(get("/api/roles")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users/" + customerUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleName\":\"KITCHEN_STAFF\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users/" + customerUser.getId() + "/roles")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleName\":\"KITCHEN_STAFF\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasItems("CUSTOMER", "KITCHEN_STAFF")));

        mockMvc.perform(delete("/api/users/" + customerUser.getId() + "/roles/CUSTOMER")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasItem("KITCHEN_STAFF")))
                .andExpect(jsonPath("$.roles", not(hasItem("CUSTOMER"))));

        // Cannot revoke the user's last remaining role
        mockMvc.perform(delete("/api/users/" + customerUser.getId() + "/roles/KITCHEN_STAFF")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCanOnlyAccessOwnProfileUnlessAdmin() throws Exception {
        mockMvc.perform(get("/api/users/" + customerUser.getId())
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("customer@foodhub.com"));

        mockMvc.perform(get("/api/users/" + adminUser.getId())
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/users/" + customerUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    @Test
    void internalRolesEndpointRequiresInternalGatewayKeyOrAdmin() throws Exception {
        mockMvc.perform(get("/api/users/internal/roles")
                        .param("supabaseUserId", customerUser.getSupabaseUserId()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users/internal/roles")
                        .header("Authorization", "Bearer " + customerJwt)
                        .param("supabaseUserId", customerUser.getSupabaseUserId()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/internal/roles")
                        .header(InternalApiKeyFilter.INTERNAL_KEY_HEADER, "test-internal-gateway-key")
                        .param("supabaseUserId", customerUser.getSupabaseUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasItem("CUSTOMER")));
    }

    @Test
    void internalJwtConfigEndpointRequiresInternalGatewayKeyOrAdmin() throws Exception {
        mockMvc.perform(get("/api/users/internal/jwt-config"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users/internal/jwt-config")
                        .header("Authorization", "Bearer " + customerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/internal/jwt-config")
                        .header(InternalApiKeyFilter.INTERNAL_KEY_HEADER, "test-internal-gateway-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jwksUri").value("https://test.supabase.co/auth/v1/.well-known/jwks.json"));
    }
}
