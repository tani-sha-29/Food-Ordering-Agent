package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface CartRepo extends JpaRepository<Cart, Long> {
    /** Row lock: serialises every change and order placement for one user. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cart> findByUserId(Long userId);
}
