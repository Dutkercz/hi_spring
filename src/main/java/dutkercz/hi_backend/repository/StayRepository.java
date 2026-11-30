package dutkercz.hi_backend.repository;

import dutkercz.hi_backend.model.Stay;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface StayRepository extends JpaRepository<Stay, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stay s where s.id = :id")
    Optional<Stay> findByIdForUpdate(@Param("id") Long id);

    List<Stay> findAllByCheckOutBetween(LocalDateTime firstDay, LocalDateTime lastDay);

    List<Stay> findAllByCheckInBetween(LocalDateTime firstDay, LocalDateTime lastDay);

    List<Stay> findAllByClientId(Long idClient);
}
