package com.revpay.invoiceloanservice.client;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@FeignClient(name = "notification-service", fallback = NotificationClientFallback.class)
public interface NotificationClient {
    @PostMapping("/internal/notifications/create")
    void createNotification(@RequestBody Map<String, Object> payload);
}
