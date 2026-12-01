package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.dto.LoginRequestDto;
import dutkercz.hi_backend.factory.UserFactory;
import dutkercz.hi_backend.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.AutoConfigureJsonTesters;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.json.JacksonTester;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@AutoConfigureJsonTesters
class AuthControllerTest extends DefaultAbstractContainerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private JacksonTester<LoginRequestDto> requestJacksonTester;
    @Autowired
    private UserRepository userRepository;

    @Test
    @Transactional
    void loginReturnsAccessTokenAndRefreshCookie() throws Exception {
        userRepository.save(UserFactory.createUser(encoder));
        var login = new LoginRequestDto("auth-test@email.com", "StrongPass123");
        mockMvc.perform(post("/api/v1/auth")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJacksonTester.write(login).getJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(cookie().exists("refreshToken"))
                .andExpect(cookie().maxAge("refreshToken", 86400));
    }

    @Test
    @Transactional
    void refreshTokenReturnsNewAccessTokenAndCookie() throws Exception {
        userRepository.save(UserFactory.createUser(encoder));
        var login = new LoginRequestDto("auth-test@email.com", "StrongPass123");

        var refreshToken = mockMvc.perform(post("/api/v1/auth")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJacksonTester.write(login).getJson()))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("refreshToken"))
                .andReturn().getResponse().getCookie("refreshToken");

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                        .cookie(new Cookie("refreshToken", refreshToken.getValue())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(cookie().exists("refreshToken"))
                .andExpect(cookie().maxAge("refreshToken", 86400));
    }
}
