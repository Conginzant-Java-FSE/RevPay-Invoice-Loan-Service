package com.revpay.invoiceloanservice.repository;
import com.revpay.invoiceloanservice.enums.LoanStatus;
import com.revpay.invoiceloanservice.model.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.util.Optional;
@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {
    Page<Loan> findByUserOrderByCreatedAtDesc(User user, Pageable pageable);
    Optional<Loan> findByLoanIdAndUser(Long loanId, User user);
    @Query("SELECT COALESCE(SUM(l.loanAmount),0) FROM Loan l WHERE l.user=:user AND l.status IN :statuses")
    BigDecimal sumLoanAmountByUserAndStatuses(@Param("user") User user, @Param("statuses") java.util.List<LoanStatus> statuses);
}
