package com.revpay.invoiceloanservice.client;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;

@Component
public class WalletClientFallback implements WalletClient {
    private static final Logger log = LoggerFactory.getLogger(WalletClientFallback.class);
    @Override
    public BigDecimal creditWallet(Long userId, BigDecimal amount) {
        throw new RuntimeException("wallet-service unavailable — cannot disburse loan");
    }
    @Override
    public BigDecimal debitWallet(Long userId, BigDecimal amount) {
        throw new RuntimeException("wallet-service unavailable — cannot process repayment");
    }
}
