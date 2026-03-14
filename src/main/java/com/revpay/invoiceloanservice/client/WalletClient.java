package com.revpay.invoiceloanservice.client;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@FeignClient(name = "wallet-service", fallback = WalletClientFallback.class)
public interface WalletClient {
    @PostMapping("/internal/wallet/credit")
    BigDecimal creditWallet(@RequestParam Long userId, @RequestParam BigDecimal amount);

    @PostMapping("/internal/wallet/debit")
    BigDecimal debitWallet(@RequestParam Long userId, @RequestParam BigDecimal amount);
}
