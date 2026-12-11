package com.daymate.backend.auth;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:daymate-auth;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.auth.jwt-expiration=PT1H",
        "app.auth.rate-limit.login-max-failures=2"
})
@AutoConfigureMockMvc
class AuthControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private AuthRateLimitEventRepository rateLimitRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearAuthData() {
        userRepository.deleteAll();
        rateLimitRepository.deleteAll();
    }

    @Test
    void signupCreatesUserWithHashedPasswordAndReturnsToken() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "Sara_Ahmadi",
                                  "email": "SARA@example.com",
                                  "password": "secure-password"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.user.fullName").value("Sara_Ahmadi"))
                .andExpect(jsonPath("$.user.username").value("sara_ahmadi"))
                .andExpect(jsonPath("$.user.email").value("sara@example.com"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());

        UserAccount user = userRepository.findByEmail("sara@example.com").orElseThrow();
        assertThat(user.getUsername()).isEqualTo("sara_ahmadi");
        assertThat(user.getPasswordHash()).isNotEqualTo("secure-password");
        assertThat(passwordEncoder.matches("secure-password", user.getPasswordHash())).isTrue();
    }

    @Test
    void signupRejectsDuplicateEmail() throws Exception {
        signup("sara_ahmadi", "sara@example.com", "secure-password");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "another_user",
                                  "email": "SARA@example.com",
                                  "password": "another-password"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_in_use"));
    }

    @Test
    void signupRejectsDuplicateUsernameRegardlessOfCase() throws Exception {
        signup("sara_ahmadi", "sara@example.com", "secure-password");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": " SARA_AHMADI ",
                                  "email": "another@example.com",
                                  "password": "another-password"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("username_in_use"));
    }

    @Test
    void loginAcceptsEitherIdentifierAndRejectsWrongPassword() throws Exception {
        signup("sara_ahmadi", "sara@example.com", "secure-password");

        login("SARA@example.com", "secure-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("sara@example.com"));

        login(" SARA_AHMADI ", "secure-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("sara_ahmadi"));

        login("sara_ahmadi", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    void loginLimitsFailuresAcrossUsernameAndEmail() throws Exception {
        signup("sara_ahmadi", "sara@example.com", "secure-password");

        login("sara_ahmadi", "wrong-password").andExpect(status().isUnauthorized());
        login("sara@example.com", "wrong-password").andExpect(status().isUnauthorized());
        login("sara_ahmadi", "secure-password").andExpect(status().isTooManyRequests());
        login("sara@example.com", "secure-password").andExpect(status().isTooManyRequests());
    }

    @Test
    void existingAccountWithoutAUsernameCanStillSignInWithEmail() throws Exception {
        userRepository.saveAndFlush(new UserAccount(
                "Sara Ahmadi", null, "sara@example.com", passwordEncoder.encode("secure-password")));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "sara@example.com",
                                  "password": "secure-password"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.fullName").value("Sara Ahmadi"))
                .andExpect(jsonPath("$.user.username").doesNotExist());
    }

    @Test
    void currentUserRequiresAndAcceptsBearerToken() throws Exception {
        MvcResult signup = signup("sara_ahmadi", "sara@example.com", "secure-password");
        String token = JsonPath.read(signup.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("sara_ahmadi"))
                .andExpect(jsonPath("$.email").value("sara@example.com"));
    }

    @Test
    void refreshRestoresSessionAndLogoutRevokesIt() throws Exception {
        MvcResult signup = signup("sara_ahmadi", "sara@example.com", "secure-password");
        Cookie cookie = signup.getResponse().getCookie("daymate_refresh");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();

        MvcResult refresh = mockMvc.perform(post("/api/auth/refresh").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("sara_ahmadi"))
                .andReturn();
        String token = JsonPath.read(refresh.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signupValidatesInput() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void updatesAndPersistsUserThemePreference() throws Exception {
        MvcResult result = signup("theme_user", "theme@example.com", "secure-password");
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").value("classic"));

        mockMvc.perform(patch("/api/auth/preferences")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "theme": "icpc"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").value("icpc"));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").value("icpc"));

        mockMvc.perform(patch("/api/auth/preferences")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "theme": "unknown"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.theme").exists());
    }

    private MvcResult signup(String username, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, email, password)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "identifier": "%s",
                          "password": "%s"
                        }
                        """.formatted(identifier, password)));
    }
}
