package com.multi.tenancy.service;

import com.multi.tenancy.context.TenantContext;
import com.multi.tenancy.entity.Order;
import com.multi.tenancy.entity.Product;
import com.multi.tenancy.exception.InsufficientStockException;
import com.multi.tenancy.exception.ResourceNotFoundException;
import com.multi.tenancy.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final ProductService productService;

    public OrderService(OrderRepository orderRepository, ProductService productService) {
        this.orderRepository = orderRepository;
        this.productService = productService;
    }

    @Transactional(readOnly = true)
    public List<Order> findAll() {
        return orderRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Order findById(Long id) {
        return orderRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Order> findByCustomer(String email) {
        return orderRepository.findByCustomerEmail(email);
    }

    /**
     * Place an order — multi-step transactional operation:
     *   1. Fetch product
     *   2. Decrement stock (calls ProductService.adjustStock inside the SAME transaction)
     *   3. Persist the Order
     *
     * If stock decrement fails (InsufficientStockException) → entire transaction rolls back,
     * order is NOT persisted and stock is NOT touched.
     *
     * productService.adjustStock is called with REQUIRED propagation, so it joins
     * this transaction rather than starting a new one.
     */
    @Transactional(propagation = Propagation.REQUIRED,
                   rollbackFor = {InsufficientStockException.class, Exception.class})
    public Order placeOrder(Long productId, int quantity, String customerEmail) {
        log.info("[tenant={}] Placing order: product={} qty={} customer={}",
            TenantContext.getTenantId(), productId, quantity, customerEmail);

        Product product = productService.findById(productId);

        // Decrement stock — rolls back the whole TX if stock insufficient
        productService.adjustStock(productId, -quantity);

        Order order = new Order(product, quantity, customerEmail);
        order.setStatus(Order.Status.CONFIRMED);
        Order saved = orderRepository.save(order);

        log.info("[tenant={}] Order placed id={} total={}",
            TenantContext.getTenantId(), saved.getId(), saved.getTotalPrice());

        return saved;
    }

    /**
     * Cancel an order and restore stock.
     * Uses REQUIRES_NEW so cancellation always persists
     * even if called from an outer failing transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order cancelOrder(Long orderId) {
        Order order = findById(orderId);

        if (order.getStatus() == Order.Status.CANCELLED) {
            throw new IllegalStateException("Order " + orderId + " is already cancelled");
        }
        if (order.getStatus() == Order.Status.SHIPPED) {
            throw new IllegalStateException("Cannot cancel shipped order " + orderId);
        }

        // Restore stock in the same transaction
        productService.adjustStock(order.getProduct().getId(), order.getQuantity());

        order.setStatus(Order.Status.CANCELLED);
        return orderRepository.save(order);
    }
}
