package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.exceptions.GlobalExceptionHandler;
import dutkercz.hi_backend.factory.UserFactory;
import dutkercz.hi_backend.repository.UserRepository;
import dutkercz.hi_backend.service.JwtService;
import dutkercz.hi_backend.service.UserService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthLoginFailureTest {

    @ParameterizedTest
    @ValueSource(strings = {"auth-test@email.com", "missing@email.com"})
    void loginReturnsSameErrorForWrongPasswordAndUnknownEmail(String email) throws Exception {
        var encoder = new BCryptPasswordEncoder();
        var userRepository = mock(UserRepository.class);
        var user = UserFactory.createUser(encoder);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        var userService = new UserService(userRepository, encoder, null, null, null, null);
        var authenticationProvider = new DaoAuthenticationProvider(userService);
        authenticationProvider.setPasswordEncoder(encoder);
        var controller = new AuthController(mock(JwtService.class), new ProviderManager(authenticationProvider));
        var mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(post("/api/v1/auth")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "%s", "password": "WrongPass123"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos"))
                .andExpect(cookie().doesNotExist("refreshToken"));
    }
}
