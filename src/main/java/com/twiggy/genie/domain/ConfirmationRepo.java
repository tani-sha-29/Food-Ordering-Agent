package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ConfirmationRepo extends JpaRepository<Confirmation, UUID> {
    @Modifying
    @Query("delete from Confirmation c where c.userId = ?1 and c.usedAt is null")
    void invalidateUnused(Long userId);
}
