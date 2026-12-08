package dutkercz.hi_backend.repository;

import dutkercz.hi_backend.model.Otp;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OtpRepository extends JpaRepository<Otp, Long> {

    Optional<Otp> findByOtpHash(String otpHash);

    @Query("SELECT o.user.id FROM Otp o WHERE o.otpHash = :otpHash")
    Optional<Long> findUserIdByOtpHash(@Param("otpHash") String otpHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Otp o WHERE o.otpHash = :otpHash")
    Optional<Otp> findByOtpHashForUpdate(@Param("otpHash") String otpHash);

    @Modifying
    @Query("DELETE FROM Otp o WHERE o.user.id = :userId")
    void deleteForUser(@Param("userId") Long userId);
}
