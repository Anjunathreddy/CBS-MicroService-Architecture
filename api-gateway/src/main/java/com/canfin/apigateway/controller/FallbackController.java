package com.canfin.apigateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    private Map<String, String> buildResponse(String service, String message) {
        Map<String, String> response = new HashMap<>();
        response.put("service", service);
        response.put("message", message);
        return response;
    }

    @RequestMapping("/auth")
    public ResponseEntity<Map<String, String>> authFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("auth-service", "Auth service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/branches")
    public ResponseEntity<Map<String, String>> branchFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("branch-service", "Branch service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/customers")
    public ResponseEntity<Map<String, String>> customerFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("customer-service", "Customer service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/deposits")
    public ResponseEntity<Map<String, String>> depositFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("deposit-service", "Deposit service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/loans")
    public ResponseEntity<Map<String, String>> loanFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("loan-service", "Loan service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/savings")
    public ResponseEntity<Map<String, String>> savingsFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("savings-service", "Savings service is currently unavailable. Please try again later."));
    }

    @RequestMapping("/ai")
    public ResponseEntity<Map<String, String>> aiFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildResponse("ai-assistant-service", "AI assistant service is currently unavailable. Please try again later."));
    }
}
