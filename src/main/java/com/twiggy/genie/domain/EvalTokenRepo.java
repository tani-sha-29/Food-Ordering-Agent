package com.twiggy.genie.domain;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface EvalTokenRepo extends JpaRepository<EvalToken, String> {

}
