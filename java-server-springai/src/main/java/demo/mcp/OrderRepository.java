package demo.mcp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data 由 method 名自動生成 SQL */
public interface OrderRepository extends JpaRepository<CustomerOrder, String> {

    // SELECT * FROM orders WHERE customer_id = ? ORDER BY id
    List<CustomerOrder> findByCustomerIdOrderById(String customerId);
}
