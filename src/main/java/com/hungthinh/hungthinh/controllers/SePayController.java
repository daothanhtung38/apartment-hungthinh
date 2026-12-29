package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.configunation.SePayProperties;
import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.entities.enums.SePayEventStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.global.PageResponse;
import com.hungthinh.hungthinh.services.interfaces.ISePayService;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SePayController extends ApiBaseController {
    private final ISePayService service;
    private final SePayProperties properties;
    private final JsonMapper json;
    private final Validator validator;

    @PostMapping("/invoices/{invoiceNumber}/sepay/qr")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','ACCOUNTANT','RESIDENT')")
    public ResponseEntity<ApiResult<SePayQrResponse>> qr(@PathVariable String invoiceNumber,
            @Valid @RequestBody(required = false) SePayQrRequest request) {
        return executeApiResult(() -> service.createQr(invoiceNumber, request));
    }

    @GetMapping("/payments/sepay/events")
    @PreAuthorize("hasAnyRole('ADMIN','ACCOUNTANT')")
    public ResponseEntity<ApiResult<PageResponse<SePayEventResponse>>> events(
            @RequestParam(required = false) SePayEventStatus status, Pageable pageable) {
        return executeApiResult(() -> service.getEvents(status, pageable));
    }

    @PostMapping(value = "/payments/sepay/webhook", consumes = "application/json")
    public ResponseEntity<Map<String, Object>> webhook(@RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) byte[] body) {
        if (!properties.isEnabled()) return ResponseEntity.status(503).body(Map.of("success", false));
        String expected = "Apikey " + properties.getWebhookApiKey();
        if (properties.getWebhookApiKey().length() < 32 || authorization == null
                || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), authorization.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(401).body(Map.of("success", false));
        }
        if (body == null || body.length == 0 || body.length > 16384)
            return ResponseEntity.badRequest().body(Map.of("success", false));
        SePayWebhookRequest request;
        try { request = json.readValue(body, SePayWebhookRequest.class); }
        catch (JacksonException exception) { return ResponseEntity.badRequest().body(Map.of("success", false)); }
        if (request == null || !validator.validate(request).isEmpty())
            return ResponseEntity.badRequest().body(Map.of("success", false));
        service.receive(request);
        // HTTP 201 also supports older SePay webhook configurations requiring this status.
        return ResponseEntity.status(201).body(Map.of("success", true));
    }
}
