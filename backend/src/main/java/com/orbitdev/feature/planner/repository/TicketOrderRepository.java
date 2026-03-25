package com.orbitdev.feature.planner.repository;

import com.orbitdev.feature.planner.model.TicketOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TicketOrderRepository extends JpaRepository<TicketOrder, UUID> {

    List<TicketOrder> findByDevPlanIdOrderByPositionAsc(UUID devPlanId);

    void deleteByDevPlanId(UUID devPlanId);
}
