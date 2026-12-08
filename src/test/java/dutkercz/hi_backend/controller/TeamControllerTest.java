package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.model.Otp;
import dutkercz.hi_backend.model.User;
import dutkercz.hi_backend.model.enums.UserRole;
import dutkercz.hi_backend.repository.OtpRepository;
import dutkercz.hi_backend.repository.UserRepository;
import dutkercz.hi_backend.service.JwtService;
import dutkercz.hi_backend.service.utils.Hasher;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Transactional
class TeamControllerTest extends DefaultAbstractContainerTest {

    private static final String TEAM = "/api/v1/users/team";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private OtpRepository otps;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManager entityManager;

    @Test
    void listsProfilesWithoutCredentialsAndRequiresAnAdministrator() throws Exception {
        var admin = createUser("Beatriz", "team-admin@example.test", UserRole.ADMIN);
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        employee.setRefreshToken("stored-token");

        mockMvc.perform(get(TEAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(TEAM).with(user(employee.getEmail()).roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(TEAM).header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(employee.getId()))
                .andExpect(jsonPath("$[0].fullName").value("Ana"))
                .andExpect(jsonPath("$[0].email").value(employee.getEmail()))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[0].createdAt").isString())
                .andExpect(jsonPath("$[0].hasPhoto").value(false))
                .andExpect(jsonPath("$[*].password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[*].refreshToken").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[*].fileName").doesNotHaveJsonPath());
    }

    @Test
    void updatesProfileAndRevokesPreviousCredentialsWhenTheEmailChanges() throws Exception {
        var admin = createUser("Beatriz", "team-admin@example.test", UserRole.ADMIN);
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        var oldEmail = employee.getEmail();
        var oldAccess = bearer(employee);
        var oldRefresh = jwtService.generateRefreshToken(employee);
        var oldOtp = "old-email-recovery-code";
        var oldOtpHash = Hasher.generateHash(oldOtp);
        otps.save(new Otp(employee, oldOtpHash));

        mockMvc.perform(put(TEAM + "/{id}", employee.getId())
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateRequest("Ana Rocha", "NEW-ADDRESS@example.test", "ADMIN", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Ana Rocha"))
                .andExpect(jsonPath("$.email").value("new-address@example.test"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.updatedAt").isString());

        createUser("Outra pessoa", oldEmail, UserRole.ADMIN);
        mockMvc.perform(get(TEAM).header("Authorization", oldAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh-token").cookie(new Cookie("refreshToken", oldRefresh)))
                .andExpect(status().isUnauthorized());
        assertThat(otps.findByOtpHash(oldOtpHash)).isEmpty();
        mockMvc.perform(post("/api/v1/users/recovery-pw").contentType(MediaType.APPLICATION_JSON)
                        .content(recoveryRequest(oldOtp)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDuplicateEmailsAndProtectsTheSignedInAdministrator() throws Exception {
        var admin = createUser("Beatriz", "team-admin@example.test", UserRole.ADMIN);
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        var authorization = bearer(admin);

        mockMvc.perform(put(TEAM + "/{id}", employee.getId())
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateRequest("Ana", "TEAM-ADMIN@example.test", "USER", true)))
                .andExpect(status().isConflict());
        mockMvc.perform(put(TEAM + "/{id}", admin.getId())
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateRequest("Beatriz", admin.getEmail(), "USER", true)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete(TEAM + "/{id}", admin.getId()).header("Authorization", authorization))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deactivatesExistingSessionsAndDeletesTheAccountWithItsRecoveryCodes() throws Exception {
        var admin = createUser("Beatriz", "team-admin@example.test", UserRole.ADMIN);
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        var employeeAccess = bearer(employee);
        var employeeRefresh = jwtService.generateRefreshToken(employee);
        var authorization = bearer(admin);

        mockMvc.perform(put(TEAM + "/{id}", employee.getId())
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateRequest("Ana", employee.getEmail(), "USER", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/users").header("Authorization", employeeAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh-token").cookie(new Cookie("refreshToken", employeeRefresh)))
                .andExpect(status().isUnauthorized());

        otps.saveAndFlush(new Otp(employee, "dependent-recovery-code"));
        entityManager.clear();
        mockMvc.perform(delete(TEAM + "/{id}", employee.getId()).header("Authorization", authorization))
                .andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();
        assertThat(users.findById(employee.getId())).isEmpty();
        assertThat(otps.findByOtpHash("dependent-recovery-code")).isEmpty();
        mockMvc.perform(delete(TEAM + "/{id}", employee.getId()).header("Authorization", authorization))
                .andExpect(status().isNotFound());
    }

    @Test
    void servesAnEmployeePhotoToAdministrators() throws Exception {
        var admin = createUser("Beatriz", "team-admin@example.test", UserRole.ADMIN);
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        var image = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl2nX0AAAAASUVORK5CYII=");
        var upload = new MockMultipartFile("file", "profile.png", "image/png", image);

        try {
            mockMvc.perform(multipart("/api/v1/users/updaload-img").file(upload)
                            .header("Authorization", bearer(employee)))
                    .andExpect(status().isOk());
            mockMvc.perform(get(TEAM + "/{id}/photo", employee.getId()).header("Authorization", bearer(employee)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(TEAM + "/{id}/photo", employee.getId()).header("Authorization", bearer(admin)))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(image));
        } finally {
            if (employee.getFileName() != null) {
                Files.deleteIfExists(Path.of("imagens_app", employee.getFileName()));
            }
        }
    }

    @Test
    void acceptsARecoveryCodeForAnActiveAccountOnlyOnce() throws Exception {
        var employee = createUser("Ana", "team-analyst@example.test", UserRole.USER);
        var recoveryCode = "current-email-recovery-code";
        otps.save(new Otp(employee, Hasher.generateHash(recoveryCode)));

        mockMvc.perform(post("/api/v1/users/recovery-pw").contentType(MediaType.APPLICATION_JSON)
                        .content(recoveryRequest(recoveryCode)))
                .andExpect(status().isOk());
        assertThat(passwordEncoder.matches("NewPassword123", employee.getPassword())).isTrue();
        mockMvc.perform(post("/api/v1/users/recovery-pw").contentType(MediaType.APPLICATION_JSON)
                        .content(recoveryRequest(recoveryCode)))
                .andExpect(status().isBadRequest());
    }

    private User createUser(String name, String email, UserRole role) {
        var employee = new User();
        employee.setFullName(name);
        employee.setEmail(email);
        employee.setRole(role);
        employee.setPassword("stored-password");
        return users.saveAndFlush(employee);
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateAccessToken(user);
    }

    private String updateRequest(String name, String email, String role, boolean active) {
        return """
                {"fullName":"%s","email":"%s","role":"%s","active":%s}
                """.formatted(name, email, role, active);
    }

    private String recoveryRequest(String code) {
        return """
                {"otpCode":"%s","password":"NewPassword123"}
                """.formatted(code);
    }
}
