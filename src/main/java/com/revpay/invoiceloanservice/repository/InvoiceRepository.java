package com.revpay.invoiceloanservice.repository;
import com.revpay.invoiceloanservice.enums.InvoiceStatus;
import com.revpay.invoiceloanservice.model.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Page<Invoice> findByUserOrderByCreatedAtDesc(User user, Pageable pageable);
    Page<Invoice> findByUserAndStatusOrderByCreatedAtDesc(User user, InvoiceStatus status, Pageable pageable);
    Optional<Invoice> findByIdAndUser(Long id, User user);
    long countByUserAndStatus(User user, InvoiceStatus status);
    @Query("SELECT COALESCE(SUM(i.totalAmount),0) FROM Invoice i WHERE i.user=:user AND i.status=:status")
    BigDecimal sumAmountByUserAndStatus(@Param("user") User user, @Param("status") InvoiceStatus status);
}
