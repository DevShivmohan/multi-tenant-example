package com.multi.tenancy.repository;

import com.multi.tenancy.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByCustomerEmail(String customerEmail);

    List<Order> findByStatus(Order.Status status);

    @Query("SELECT o FROM Order o WHERE o.product.id = :productId")
    List<Order> findByProductId(@Param("productId") Long productId);
}
