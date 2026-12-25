package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface CartItemRepo extends JpaRepository<CartItem, Long> {
    List<CartItem> findByCartIdOrderById(Long cartId);
}
