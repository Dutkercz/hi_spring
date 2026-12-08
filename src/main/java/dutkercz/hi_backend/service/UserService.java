package dutkercz.hi_backend.service;

import dutkercz.hi_backend.dto.RecoveryPwDto;
import dutkercz.hi_backend.dto.TeamMemberResponseDto;
import dutkercz.hi_backend.dto.TeamMemberUpdateDto;
import dutkercz.hi_backend.dto.UserRequestDto;
import dutkercz.hi_backend.dto.UserResponseDto;
import dutkercz.hi_backend.exceptions.BusinessException;
import dutkercz.hi_backend.exceptions.InvalidOtpCode;
import dutkercz.hi_backend.exceptions.RateLimitExceededException;
import dutkercz.hi_backend.exceptions.ResourceExistsException;
import dutkercz.hi_backend.exceptions.ResourceNotFoundException;
import dutkercz.hi_backend.model.Otp;
import dutkercz.hi_backend.model.User;
import dutkercz.hi_backend.model.enums.EmailType;
import dutkercz.hi_backend.model.enums.UserRole;
import dutkercz.hi_backend.repository.OtpRepository;
import dutkercz.hi_backend.repository.UserRepository;
import dutkercz.hi_backend.service.utils.Hasher;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String IMG_DIR = "imagens_app/";
    private final Path dirPath = Paths.get(IMG_DIR).toAbsolutePath().normalize();
    private final MailSender mailSender;
    private final OtpRepository otpRepository;
    private final EmailRateLimiterService rateLimiterService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return findUserByEmail(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));
    }

    private Optional<User> findUserByEmail(String email) {
        return userRepository.findByEmail(email.toLowerCase());
    }

    private User requireUserByEmail(String email) {
        return findUserByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("E-mail ou senha inválidos"));
    }

    public void sendRecoveryPwMail(String username) throws NoSuchAlgorithmException {
        ConsumptionProbe probe = rateLimiterService.tryConsume(username);
        if(!probe.isConsumed()){
            long waitRefillSeconds = TimeUnit.NANOSECONDS.toMinutes(probe.getNanosToWaitForRefill());
            throw new RateLimitExceededException(waitRefillSeconds);
        }

        var otpCode = generateOTP();
        var otpHash = Hasher.generateHash(otpCode);
        var recipient = transactionTemplate.execute(transaction ->
                userRepository.findIdByUsername(username)
                        .flatMap(userRepository::findByIdForUpdate)
                        .filter(user -> user.isEnabled() && user.getEmail().equalsIgnoreCase(username))
                        .map(user -> {
                            otpRepository.save(new Otp(user, otpHash));
                            return user;
                        })
                        .orElse(null));
        if (recipient != null) {
            mailSender.sendMail(recipient, otpCode, EmailType.RECOVERY_PW);
        }
    }

    private String generateOTP() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Transactional
    public UserResponseDto registerUser(@Valid UserRequestDto requestDto) {
        var email = requestDto.email().strip().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResourceExistsException("Este e-mail já está cadastrado");
        }
        var encodedPw = passwordEncoder.encode(requestDto.password());
        var user = new User();
        user.setEmail(email);
        user.setPassword(encodedPw);
        user.setFullName(requestDto.fullName().strip());

        saveUser(user);
        return new UserResponseDto(user);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberResponseDto> listTeam() {
        return userRepository.findAllByOrderByFullNameAscIdAsc().stream()
                .map(TeamMemberResponseDto::new)
                .toList();
    }

    @Transactional
    public TeamMemberResponseDto updateTeamMember(Long id, String actorEmail, TeamMemberUpdateDto request) {
        var user = lockTeamMember(id, actorEmail);
        var active = request.active();
        if (user.getEmail().equals(actorEmail) && (request.role() != UserRole.ADMIN || !active)) {
            throw new BusinessException("Você não pode desativar ou remover o acesso administrativo da sua própria conta.");
        }

        var requestedEmail = request.email().strip();
        var email = user.getEmail().equals(requestedEmail) ? requestedEmail : requestedEmail.toLowerCase(Locale.ROOT);
        var emailChanged = !user.getEmail().equals(email);
        if (emailChanged && userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ResourceExistsException("Este e-mail já está cadastrado");
        }
        if (emailChanged || !active) {
            otpRepository.deleteForUser(id);
            user.setRefreshToken(null);
        }

        user.setFullName(request.fullName().strip());
        user.setEmail(email);
        user.setRole(request.role());
        user.setIsActive(active);
        user.setUpdateAt(LocalDateTime.now());
        saveUser(user);
        return new TeamMemberResponseDto(user);
    }

    @Transactional
    public void deleteTeamMember(Long id, String actorEmail) {
        var user = lockTeamMember(id, actorEmail);
        if (user.getEmail().equals(actorEmail)) {
            throw new BusinessException("Você não pode excluir a sua própria conta.");
        }

        userRepository.delete(user);
        var photo = userImagePath(user);
        if (photo != null) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        Files.deleteIfExists(photo);
                    } catch (IOException ex) {
                        log.warn("Não foi possível remover a foto do funcionário {}", id, ex);
                    }
                }
            });
        }
    }

    private User lockTeamMember(Long id, String actorEmail) {
        var users = userRepository.findTeamMembersForUpdate(id, actorEmail);
        var activeAdmin = users.stream().anyMatch(user -> user.getEmail().equals(actorEmail)
                && user.isEnabled() && user.getRole() == UserRole.ADMIN);
        if (!activeAdmin) {
            throw new AccessDeniedException("Você não tem permissão para realizar esta ação.");
        }
        return users.stream().filter(user -> user.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Funcionário não encontrado"));
    }

    private void saveUser(User user) {
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceExistsException("Este e-mail já está cadastrado");
        }
    }

    public UserResponseDto getUser(String username) {
        var user = requireUserByEmail(username);
        return new UserResponseDto(user);
    }

    @Transactional
    public void addUserPhoto(String username, MultipartFile image) {
        var user = requireUserByEmail(username);
        try {
            if (Files.notExists(dirPath)) {
                Files.createDirectories(dirPath);
            }
            var previousImage = userImagePath(user);
            var extension = StringUtils.getFilenameExtension(image.getOriginalFilename());
            var suffix = extension != null && extension.matches("[a-zA-Z0-9]{1,10}") ? "." + extension : "";
            var fileName = UUID.randomUUID() + suffix;
            var targetLocation = dirPath.resolve(fileName);

            try (var input = image.getInputStream()) {
                Files.copy(input, targetLocation, StandardCopyOption.REPLACE_EXISTING);
            }
            if (previousImage != null) {
                Files.deleteIfExists(previousImage);
            }
            user.setFileName(fileName);
            userRepository.save(user);

        } catch (IOException e) {
            throw new RuntimeException("Não foi possível adicionar a imagem. Tente novamente.", e);
        }
    }

    public Path loadUserImg(String username) {
        return userImagePath(requireUserByEmail(username));
    }

    public Path loadTeamMemberPhoto(Long id) {
        var user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Funcionário não encontrado"));
        return userImagePath(user);
    }

    private Path userImagePath(User user) {
        if (user.getFileName() == null) {
            return null;
        }
        var path = dirPath.resolve(user.getFileName()).normalize();
        return dirPath.equals(path.getParent()) && Files.isRegularFile(path, NOFOLLOW_LINKS) ? path : null;
    }

    @Transactional
    public void recoveryPw(RecoveryPwDto request) throws NoSuchAlgorithmException {
        var otpHash = Hasher.generateHash(request.otpCode());
        var user = otpRepository.findUserIdByOtpHash(otpHash)
                .flatMap(userRepository::findByIdForUpdate)
                .orElseThrow(() ->
                                     new ResourceNotFoundException("O código OTP informado não foi encontrado."));

        var otp = otpRepository.findByOtpHashForUpdate(otpHash)
                .orElseThrow(() ->
                                     new ResourceNotFoundException("O código OTP informado não foi encontrado."));
        if (!otp.getIsValid() ||
            !user.isEnabled() ||
            Instant.now().isAfter(otp.getCreatedAt().plusSeconds(450))) {
            throw new InvalidOtpCode("O código não está correto, expirou ou já foi utilizado.");
        }
        otp.setIsValid(false);
        user.setPassword(passwordEncoder.encode(request.password()));
    }
}
