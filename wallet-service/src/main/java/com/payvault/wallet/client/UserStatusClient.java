package com.payvault.wallet.client;

import com.payvault.wallet.dto.UserStatusResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "user-service")
public interface UserStatusClient {

    @GetMapping("/api/users/internal/{userId}/status")
    UserStatusResponse getStatus(
            @PathVariable("userId") Long userId,
            @RequestHeader("X-Internal-Token") String internalToken);
}
