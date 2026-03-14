package com.revpay.invoiceloanservice.controller;

import com.revpay.invoiceloanservice.dto.*;
import com.revpay.invoiceloanservice.service.LoanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/loans")
public class LoanController {

    @Autowired private LoanService loanService;

    @PostMapping
    public ResponseEntity<ApiResponse<LoanResponse>> apply(@RequestBody LoanApplicationRequest req) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Loan application submitted", loanService.applyForLoan(req)));
    }

    @GetMapping
    public ResponseEntity<Page<LoanResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(loanService.getAllLoans(page, size));
    }

    @GetMapping("/{loanId}")
    public ResponseEntity<ApiResponse<LoanResponse>> getById(@PathVariable Long loanId) {
        return ResponseEntity.ok(new ApiResponse<>(true, "OK", loanService.getLoan(loanId)));
    }

    @GetMapping("/{loanId}/repayment-schedule")
    public ResponseEntity<ApiResponse<List<EmiScheduleEntry>>> getSchedule(@PathVariable Long loanId) {
        return ResponseEntity.ok(new ApiResponse<>(true, "OK", loanService.getRepaymentSchedule(loanId)));
    }

    @PostMapping("/{loanId}/repay")
    public ResponseEntity<ApiResponse<LoanResponse>> repay(
            @PathVariable Long loanId, @RequestBody LoanRepayRequest req) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Repayment successful", loanService.makeRepayment(loanId, req)));
    }
}
