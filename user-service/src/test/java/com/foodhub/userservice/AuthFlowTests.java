package com.foodhub.userservice;

import com.foodhub.userservice.repository.UserRepository;
import com.foodhub.userservice.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class AuthFlowTests {

    private static final String SIGNUP = """
            {"email":"Test.User@example.com","password":"password123","firstName":"Test","lastName":"User"}""";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void signUpVerifyAndLogIn() throws Exception {
        call("signup", SIGNUP).andExpect(status().isCreated());
        call("signup", SIGNUP).andExpect(status().isConflict());

        call("login", login("password123")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Please verify your email before logging in."));
        call("login", login("wrong-password")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password."));

        String token = emailedToken("Confirm Your Email");
        call("verify-email", "{\"token\":\"" + token + "\"}").andExpect(status().isOk());
        call("login", login("password123")).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("test.user@example.com"));

        // A verification token must not be usable to reset the password.
        call("reset-password", reset(token)).andExpect(status().isBadRequest());
    }

    @Test
    void resetPasswordLinkWorksOnlyOnce() throws Exception {
        call("signup", SIGNUP).andExpect(status().isCreated());
        call("forgot-password", "{\"email\":\"test.user@example.com\"}").andExpect(status().isOk());
        String token = emailedToken("Reset Your Password");

        call("reset-password", reset(token)).andExpect(status().isOk());
        call("reset-password", reset(token)).andExpect(status().isBadRequest());
        call("login", login("password123")).andExpect(status().isUnauthorized());
        call("login", login("new-password123")).andExpect(status().isOk());
    }

    @Test
    void invalidInputGivesReadableErrors() throws Exception {
        call("signup", "{\"email\":\"a@example.com\",\"password\":\"short\",\"firstName\":\"Ab\",\"lastName\":\"Cd\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password must be 8 to 72 characters"));
        call("login", "not json").andExpect(status().isBadRequest());
        call("verify-email", "{\"token\":\"verify_abc_def\"}").andExpect(status().isBadRequest());
    }

    private ResultActions call(String endpoint, String body) throws Exception {
        return mockMvc.perform(post("/api/auth/" + endpoint).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String login(String password) {
        return "{\"email\":\"test.user@example.com\",\"password\":\"" + password + "\"}";
    }

    private static String reset(String token) {
        return "{\"token\":\"" + token + "\",\"newPassword\":\"new-password123\",\"confirmPassword\":\"new-password123\"}";
    }

    private String emailedToken(String subject) {
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmail(any(), eq(subject), html.capture());
        Matcher matcher = Pattern.compile("token=([A-Za-z0-9._-]+)").matcher(html.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
