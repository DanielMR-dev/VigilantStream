package com.vigilantstream.infrastructure.adapters.in.rest;

import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.out.AlertRepositoryPort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertRestController {

    private final AlertRepositoryPort alertRepositoryPort;

    public AlertRestController(AlertRepositoryPort alertRepositoryPort) {
        this.alertRepositoryPort = alertRepositoryPort;
    }

    @GetMapping("/{id}")
    public ResponseEntity<SecurityAlert> getAlertById(@PathVariable UUID id) {
        return alertRepositoryPort.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
