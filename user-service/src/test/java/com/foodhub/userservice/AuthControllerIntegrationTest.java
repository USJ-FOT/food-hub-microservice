package com.foodhub.userservice;

import com.foodhub.userservice.client.SupabaseAuthClient;
import com.foodhub.userservice.entity.User;
import com.foodhub.userservice.entity.UserStatus;
import com.foodhub.userservice.repository.UserRepository;
import com.foodhub.userservice.service.EmailService;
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
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private com.foodhub.userservice.service.UserRoleService userRoleService;

    @MockitoBean
    private SupabaseAuthClient supabaseAuthClient;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void registerCreatesUserWithCustomerRoleAndReturnsJwtSession() throws Exception {
        String supabaseId = UUID.randomUUID().toString();
        when(supabaseAuthClient.signUp(eq("alice@foodhub.com"), eq("StrongPass123!"), anyMap()))
                .thenReturn(new SupabaseAuthClient.SupabaseAuthResult(
                        supabaseId,
                        "alice@foodhub.com",
                        "supa-access-token",
                        "supa-refresh-token",
                        "Bearer",
                        3600L
                ));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alice@foodhub.com",
                                  "firstName": "Alice",
                                  "lastName": "Perera",
                                  "phone": "+94771234567",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("supa-access-token"))
                .andExpect(jsonPath("$.user.email").value("alice@foodhub.com"))
                .andExpect(jsonPath("$.user.supabaseUserId").value(supabaseId))
                .andExpect(jsonPath("$.user.roles", hasItem("CUSTOMER")));
    }

    @Test
    void registerDuplicateEmailReturnsConflict() throws Exception {
        User existing = new User();
        existing.setEmail("dup@foodhub.com");
        existing.setFirstName("Existing");
        existing.setLastName("User");
        existing.setPasswordHash("hashed");
        userRepository.save(existing);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "dup@foodhub.com",
                                  "firstName": "Dup",
                                  "lastName": "User",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void loginRejectsSuspendedUserWithForbidden() throws Exception {
        String supabaseId = UUID.randomUUID().toString();
        User suspended = new User();
        suspended.setEmail("blocked@foodhub.com");
        suspended.setSupabaseUserId(supabaseId);
        suspended.setFirstName("Blocked");
        suspended.setLastName("User");
        suspended.setPasswordHash("hashed");
        suspended.setStatus(UserStatus.SUSPENDED);
        userRepository.save(suspended);

        when(supabaseAuthClient.signInWithPassword("blocked@foodhub.com", "StrongPass123!"))
                .thenReturn(new SupabaseAuthClient.SupabaseAuthResult(
                        supabaseId,
                        "blocked@foodhub.com",
                        "token",
                        "refresh",
                        "Bearer",
                        3600L
                ));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "blocked@foodhub.com",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void meRequiresValidJwtAndAutoProvisionsSupabaseUser() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        String supabaseId = UUID.randomUUID().toString();
        String jwt = JwtTestHelper.createSupabaseToken(supabaseId, "newuser@foodhub.com", List.of("CUSTOMER"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("newuser@foodhub.com"))
                .andExpect(jsonPath("$.supabaseUserId").value(supabaseId))
                .andExpect(jsonPath("$.roles", hasItem("CUSTOMER")));
    }

    @Test
    void loginSyncsExistingUserRolesBeforeSignInWithPassword() throws Exception {
        String supabaseId = UUID.randomUUID().toString();
        User admin = new User();
        admin.setEmail("adminlogin@foodhub.com");
        admin.setSupabaseUserId(supabaseId);
        admin.setFirstName("Admin");
        admin.setLastName("User");
        admin.setPasswordHash("hashed");
        admin.setStatus(UserStatus.ACTIVE);
        admin = userRepository.save(admin);
        userRoleService.assignRole(admin.getId().toString(), com.foodhub.userservice.entity.RoleName.ADMIN);
        org.mockito.Mockito.reset(supabaseAuthClient);

        when(supabaseAuthClient.signInWithPassword("adminlogin@foodhub.com", "StrongPass123!"))
                .thenReturn(new SupabaseAuthClient.SupabaseAuthResult(
                        supabaseId,
                        "adminlogin@foodhub.com",
                        "fresh-token",
                        "refresh",
                        "Bearer",
                        3600L
                ));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "adminlogin@foodhub.com",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("fresh-token"))
                .andExpect(jsonPath("$.user.roles", hasItem("ADMIN")));

        var inOrder = org.mockito.Mockito.inOrder(supabaseAuthClient);
        inOrder.verify(supabaseAuthClient).updateUserAppMetadata(eq(supabaseId), anyMap());
        inOrder.verify(supabaseAuthClient).signInWithPassword("adminlogin@foodhub.com", "StrongPass123!");
    }
}
