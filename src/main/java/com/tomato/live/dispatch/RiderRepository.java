package com.tomato.live.dispatch;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface RiderRepository extends JpaRepository<RiderEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM RiderEntity r WHERE r.id = :id")
  Optional<RiderEntity> findByIdForUpdate(UUID id);

  @Query(
      value = "SELECT * FROM riders WHERE status = 'AVAILABLE' ORDER BY updated_at ASC LIMIT 1 FOR UPDATE SKIP LOCKED",
      nativeQuery = true
  )
  Optional<RiderEntity> findFirstAvailableForUpdate();
}