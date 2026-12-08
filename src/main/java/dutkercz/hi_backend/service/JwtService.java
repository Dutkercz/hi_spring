package dutkercz.hi_backend.service;

import dutkercz.hi_backend.dto.LoginResponse;
import dutkercz.hi_backend.model.User;
import dutkercz.hi_backend.repository.UserRepository;
import dutkercz.hi_backend.service.utils.Hasher;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Date;

@Service
@RequiredArgsConstructor
@Slf4j
public class JwtService {
    private static final String SECRET_KEY = "batman-superman-flash-lanterna-HASH-256b";
    private static final Duration REFRESH_TOKEN_VALIDITY = Duration.ofDays(1);
    private final UserRepository userRepository;

    @Transactional
    public LoginResponse renewRefreshToken(String receivedRefresh,
                                    HttpServletResponse response) throws NoSuchAlgorithmException {
        String receivedHashedToken = Hasher.generateHash(receivedRefresh);
        var claims = validateRefreshToken(receivedRefresh);
        var user = userRepository.findByEmail(claims.getSubject()).filter(User::isEnabled).orElseThrow(() ->
                new JwtException("O token de renovação da sessão é inválido"));

        var tokenUserId = claims.get("userId", Long.class);
        if ((tokenUserId != null && !tokenUserId.equals(user.getId()))
                || !receivedHashedToken.equals(user.getRefreshToken())) {
            throw new JwtException("O token de renovação da sessão é inválido");
        }
        var newRefreshToken = generateRefreshToken(user);
        setCookie(newRefreshToken, response);
        return new LoginResponse( generateAccessToken(user));
    }

    //Gerar tokens :::::::::::::::
    @Transactional
    public String generateRefreshToken(User user) {
        try {
            var issuedAt = new Date();
            var refreshToken = Jwts.builder()
                .issuedAt(issuedAt)
                .expiration(Date.from(issuedAt.toInstant().plus(REFRESH_TOKEN_VALIDITY)))
                .claim("type", "refresh")
                .claim("userId", user.getId())
                .subject(user.getEmail())
                .signWith(getSingKey())
                .compact();

            user.setRefreshToken(Hasher.generateHash(refreshToken));
            return refreshToken;
        }catch (NoSuchAlgorithmException | WeakKeyException e){
            throw new WeakKeyException("Erro ao gerar token");
        }
    }

    public void setCookie(String refreshToken, HttpServletResponse response) {
        Cookie cookie = new Cookie("refreshToken", refreshToken);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath("/");
        cookie.setMaxAge(Math.toIntExact(REFRESH_TOKEN_VALIDITY.toSeconds()));
        cookie.setAttribute("SameSite", "None");
        response.addCookie(cookie);
    }

    public String generateAccessToken(User user) {
        try {
            return Jwts.builder()
                   .issuedAt(new Date())
                   .expiration(new Date(System.currentTimeMillis() + 60000))
                   .claim("type", "access")
                   .claim("userId", user.getId())
                   .subject(user.getEmail())
                   .signWith(getSingKey())
                   .compact();
        }catch (WeakKeyException e){
            throw new WeakKeyException("Erro ao gerar token");
        }
    }
    //::::::::::::::::::

    public Claims getAccessClaims(String token) {
        try {
            var claims = Jwts.parser()
                             .verifyWith(getSingKey())
                             .build()
                             .parseSignedClaims(token)
                             .getPayload();
            if(!"access".equals(claims.get("type"))){
                throw new JwtException("O token de acesso é inválido");
            }
            return claims;
        } catch (JwtException e) {
            throw new JwtException("Não foi possível validar o token de acesso");
        }
    }

    private Claims validateRefreshToken(String token){
        try {
            var claims = Jwts.parser()
                             .verifyWith(getSingKey())
                             .build()
                             .parseSignedClaims(token)
                             .getPayload();

            if (!"refresh".equals(claims.get("type", String.class))){
                throw new JwtException("O token de renovação da sessão é inválido");
            }
            return claims;
        } catch (JwtException e) {
            throw new JwtException("O token de renovação da sessão é inválido");
        }
    }

    private SecretKey getSingKey() {
        byte[] encodedKey = SECRET_KEY.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(encodedKey);
    }
}
