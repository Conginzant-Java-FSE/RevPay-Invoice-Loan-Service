package com.revpay.invoiceloanservice.service;

import com.revpay.invoiceloanservice.client.NotificationClient;
import com.revpay.invoiceloanservice.client.WalletClient;
import com.revpay.invoiceloanservice.dto.*;
import com.revpay.invoiceloanservice.enums.LoanStatus;
import com.revpay.invoiceloanservice.model.*;
import com.revpay.invoiceloanservice.repository.*;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LoanService {
    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    // Auto-approve loans below this threshold
    private static final BigDecimal AUTO_APPROVE_LIMIT = new BigDecimal("50000");
    // Annual interest rate for auto-approved loans
    private static final BigDecimal ANNUAL_RATE = new BigDecimal("8.5");

    @Autowired private LoanRepository loanRepo;
    @Autowired private UserRepository userRepo;
    @Autowired private WalletClient walletClient;
    @Autowired private NotificationClient notifClient;

    // ── Helper: current user ───────────────────────────────────────
    private User getLoggedInUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found: " + email));
    }

    // ── APPLY FOR LOAN ─────────────────────────────────────────────
    @Transactional
    public LoanResponse applyForLoan(LoanApplicationRequest req) {
        User user = getLoggedInUser();

        if (req.getLoanAmount() == null || req.getLoanAmount().compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("Loan amount must be greater than zero");
        if (req.getTenureMonths() == null || req.getTenureMonths() < 1 || req.getTenureMonths() > 60)
            throw new IllegalArgumentException("Tenure must be between 1 and 60 months");

        // Calculate EMI using standard formula: P * r * (1+r)^n / ((1+r)^n - 1)
        BigDecimal monthlyRate = ANNUAL_RATE.divide(BigDecimal.valueOf(1200), 10, RoundingMode.HALF_UP);
        BigDecimal emi = calculateEmi(req.getLoanAmount(), monthlyRate, req.getTenureMonths());
        BigDecimal totalRepayable = emi.multiply(BigDecimal.valueOf(req.getTenureMonths()))
            .setScale(2, RoundingMode.HALF_UP);

        Loan loan = new Loan();
        loan.setUser(user);
        loan.setLoanAmount(req.getLoanAmount());
        loan.setInterestRate(ANNUAL_RATE);
        loan.setTenureMonths(req.getTenureMonths());
        loan.setEmiAmount(emi);
        loan.setTotalRepayable(totalRepayable);
        loan.setAmountPaid(BigDecimal.ZERO);
        loan.setPurpose(req.getPurpose());
        loan.setStatus(LoanStatus.PENDING);

        // Auto-approve if below threshold — disburse immediately
        if (req.getLoanAmount().compareTo(AUTO_APPROVE_LIMIT) < 0) {
            loan.setStatus(LoanStatus.APPROVED);
            loan.setDisbursedAt(LocalDateTime.now());
            loanRepo.save(loan);

            // Credit wallet
            walletClient.creditWallet(user.getId(), req.getLoanAmount());
            loan.setStatus(LoanStatus.ACTIVE);
            loanRepo.save(loan);

            notify(user.getId(),
                "Your loan of ₹" + req.getLoanAmount() + " has been approved and disbursed to your wallet.",
                "LOAN_APPROVED");
            log.info("Loan auto-approved and disbursed for user={} amount={}", user.getEmail(), req.getLoanAmount());
        } else {
            // Large loans require manual review — saved as PENDING
            loanRepo.save(loan);
            notify(user.getId(),
                "Your loan application of ₹" + req.getLoanAmount() + " is under review.",
                "GENERAL");
            log.info("Loan application pending review for user={} amount={}", user.getEmail(), req.getLoanAmount());
        }

        return toResponse(loan);
    }

    // ── GET ALL LOANS ──────────────────────────────────────────────
    public Page<LoanResponse> getAllLoans(int page, int size) {
        User user = getLoggedInUser();
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return loanRepo.findByUserOrderByCreatedAtDesc(user, pageable).map(this::toResponse);
    }

    // ── GET SINGLE LOAN ────────────────────────────────────────────
    public LoanResponse getLoan(Long loanId) {
        User user = getLoggedInUser();
        Loan loan = loanRepo.findByLoanIdAndUser(loanId, user)
            .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        return toResponse(loan);
    }

    // ── REPAYMENT SCHEDULE ─────────────────────────────────────────
    public List<EmiScheduleEntry> getRepaymentSchedule(Long loanId) {
        User user = getLoggedInUser();
        Loan loan = loanRepo.findByLoanIdAndUser(loanId, user)
            .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        BigDecimal monthlyRate = loan.getInterestRate()
            .divide(BigDecimal.valueOf(1200), 10, RoundingMode.HALF_UP);
        BigDecimal balance = loan.getLoanAmount();
        List<EmiScheduleEntry> schedule = new ArrayList<>();
        LocalDate dueDate = loan.getDisbursedAt() != null
            ? loan.getDisbursedAt().toLocalDate().plusMonths(1)
            : LocalDate.now().plusMonths(1);

        for (int i = 1; i <= loan.getTenureMonths(); i++) {
            BigDecimal interest = balance.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principal = loan.getEmiAmount().subtract(interest).setScale(2, RoundingMode.HALF_UP);
            if (i == loan.getTenureMonths()) {
                // Last EMI — absorb any rounding remainder
                principal = balance;
            }
            balance = balance.subtract(principal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            schedule.add(EmiScheduleEntry.builder()
                .installmentNumber(i)
                .dueDate(dueDate)
                .emiAmount(loan.getEmiAmount())
                .principalComponent(principal)
                .interestComponent(interest)
                .outstandingBalance(balance)
                .build());
            dueDate = dueDate.plusMonths(1);
        }
        return schedule;
    }

    // ── MAKE REPAYMENT ─────────────────────────────────────────────
    @Transactional
    public LoanResponse makeRepayment(Long loanId, LoanRepayRequest req) {
        User user = getLoggedInUser();
        Loan loan = loanRepo.findByLoanIdAndUser(loanId, user)
            .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        if (loan.getStatus() != LoanStatus.ACTIVE)
            throw new IllegalStateException("Only ACTIVE loans can be repaid");
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("Repayment amount must be greater than zero");

        BigDecimal outstanding = loan.getTotalRepayable().subtract(loan.getAmountPaid());
        BigDecimal repayAmount = req.getAmount().min(outstanding); // Cap at outstanding

        walletClient.debitWallet(user.getId(), repayAmount);

        BigDecimal newAmountPaid = loan.getAmountPaid().add(repayAmount).setScale(2, RoundingMode.HALF_UP);
        loan.setAmountPaid(newAmountPaid);

        // Close loan if fully repaid
        if (newAmountPaid.compareTo(loan.getTotalRepayable()) >= 0) {
            loan.setStatus(LoanStatus.CLOSED);
            notify(user.getId(), "Your loan of ₹" + loan.getLoanAmount() + " has been fully repaid. Loan closed.", "GENERAL");
            log.info("Loan {} fully repaid and closed for user={}", loanId, user.getEmail());
        } else {
            notify(user.getId(),
                "EMI payment of ₹" + repayAmount + " received. Outstanding: ₹" + outstanding.subtract(repayAmount),
                "GENERAL");
        }

        loanRepo.save(loan);
        return toResponse(loan);
    }

    // ── EMI CALCULATION (standard formula) ────────────────────────
    // P * r * (1+r)^n  /  ((1+r)^n - 1)
    private BigDecimal calculateEmi(BigDecimal principal, BigDecimal monthlyRate, int tenureMonths) {
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0)
            return principal.divide(BigDecimal.valueOf(tenureMonths), 2, RoundingMode.HALF_UP);

        BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate);
        BigDecimal power = onePlusR.pow(tenureMonths, new MathContext(10, RoundingMode.HALF_UP));
        BigDecimal numerator = principal.multiply(monthlyRate).multiply(power);
        BigDecimal denominator = power.subtract(BigDecimal.ONE);
        return numerator.divide(denominator, 2, RoundingMode.HALF_UP);
    }

    // ── entity → DTO ──────────────────────────────────────────────
    private LoanResponse toResponse(Loan loan) {
        BigDecimal outstanding = loan.getTotalRepayable() != null && loan.getAmountPaid() != null
            ? loan.getTotalRepayable().subtract(loan.getAmountPaid()).max(BigDecimal.ZERO)
            : loan.getLoanAmount();
        return LoanResponse.builder()
            .loanId(loan.getLoanId())
            .loanAmount(loan.getLoanAmount())
            .interestRate(loan.getInterestRate())
            .tenureMonths(loan.getTenureMonths())
            .emiAmount(loan.getEmiAmount())
            .totalRepayable(loan.getTotalRepayable())
            .amountPaid(loan.getAmountPaid())
            .outstandingAmount(outstanding)
            .purpose(loan.getPurpose())
            .status(loan.getStatus())
            .rejectionReason(loan.getRejectionReason())
            .disbursedAt(loan.getDisbursedAt())
            .createdAt(loan.getCreatedAt())
            .build();
    }

    private void notify(Long userId, String msg, String type) {
        try { notifClient.createNotification(Map.of("userId", userId, "message", msg, "type", type)); }
        catch (Exception e) { log.warn("Notification failed: {}", e.getMessage()); }
    }
}
