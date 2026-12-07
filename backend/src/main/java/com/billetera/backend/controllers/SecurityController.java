package com.billetera.backend.controllers;

import com.billetera.backend.dtos.ChangePinRequest;
import com.billetera.backend.dtos.FreezeTransfersRequest;
import com.billetera.backend.dtos.SecuritySettingsResponse;
import com.billetera.backend.security.AuthenticatedUser;
import com.billetera.backend.services.PinSecurityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/security")
@RequiredArgsConstructor
public class SecurityController {

    private final PinSecurityService pinSecurityService;

    @GetMapping("/settings")
    public ResponseEntity<SecuritySettingsResponse> getSettings(
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(pinSecurityService.getSettings(currentUser.userId()));
    }

    @PutMapping("/pin")
    public ResponseEntity<SecuritySettingsResponse> changePin(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody ChangePinRequest request
    ) {
        return ResponseEntity.ok(pinSecurityService.changePin(currentUser.userId(), request));
    }

    @PatchMapping("/freeze-transfers")
    public ResponseEntity<SecuritySettingsResponse> freezeTransfers(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody FreezeTransfersRequest request
    ) {
        return ResponseEntity.ok(pinSecurityService.setTransfersFrozen(currentUser.userId(), request.frozen()));
    }
}
