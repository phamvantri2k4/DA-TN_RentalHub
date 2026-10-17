package rentalhub_be.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.entities.Account;
import rentalhub_be.entities.User;

@Component
public class JwtService {

    private static final String CLAIM_USER_ID = "userId";
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_FULL_NAME = "fullName";
    private static final String CLAIM_ROLE = "role";

    private final Key signingKey;
    private final long expirationMillis;

    public JwtService(@Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-minutes:60}") long expirationMinutes) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = expirationMinutes * 60_000L;
    }

    public String generateToken(Account account, User user) {
        Date issuedAt = new Date();
        return Jwts.builder()
                .setSubject(String.valueOf(account.getId()))
                .claim(CLAIM_USER_ID, String.valueOf(user.getId()))
                .claim(CLAIM_USERNAME, account.getUsername())
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_FULL_NAME, user.getFullName())
                .claim(CLAIM_ROLE, account.getRole())
                .setIssuedAt(issuedAt)
                .setExpiration(new Date(issuedAt.getTime() + expirationMillis))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public AuthPrincipal parseToken(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            return new AuthPrincipal(
                    Long.valueOf(claims.getSubject()),
                    Long.valueOf(claims.get(CLAIM_USER_ID, String.class)),
                    claims.get(CLAIM_USERNAME, String.class),
                    claims.get(CLAIM_EMAIL, String.class),
                    claims.get(CLAIM_FULL_NAME, String.class),
                    claims.get(CLAIM_ROLE, String.class));
        } catch (ExpiredJwtException exception) {
            throw new AppException(ErrorCode.AUTH_TOKEN_EXPIRED,
                    "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", HttpStatus.UNAUTHORIZED);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new AppException(ErrorCode.AUTH_TOKEN_INVALID, "Token không hợp lệ.", HttpStatus.UNAUTHORIZED);
        }
    }

    public long getExpirationSeconds() {
        return expirationMillis / 1000;
    }
}
