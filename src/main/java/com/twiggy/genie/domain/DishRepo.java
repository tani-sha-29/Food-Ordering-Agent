package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DishRepo extends JpaRepository<Dish, String> {
    List<Dish> findByRestaurantId(String restaurantId);
    List<Dish> findByRestaurantIdIn(Collection<String> restaurantIds);
}
