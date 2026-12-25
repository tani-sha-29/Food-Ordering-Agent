package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface OrderRepo extends JpaRepository<FoodOrder, UUID> {
    Optional<FoodOrder> findByIdAndUserId(UUID id, Long userId);
    List<FoodOrder> findByUserIdOrderByCreatedAtDesc(Long userId);
}
