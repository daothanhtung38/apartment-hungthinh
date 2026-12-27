package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentCreateRequest;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentGetResponse;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentUpdateRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.services.interfaces.IApartmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/admin/apartment", "/api/apartments"})
@Tag(name = "Apartment Management")
@RequiredArgsConstructor
public class ApartmentController extends ApiBaseController {
    private final IApartmentService apartmentService;

    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RESIDENT')")
    @GetMapping
    public ResponseEntity<ApiResult<com.hungthinh.hungthinh.models.global.PageResponse<ApartmentGetResponse>>> getAllApartment(
            @RequestParam(required = false) String q, @RequestParam(required = false) String block,
            @RequestParam(required = false) Integer floor,
            @RequestParam(required = false) com.hungthinh.hungthinh.models.entities.enums.ApartmentStarus status,
            org.springframework.data.domain.Pageable pageable) {
        return executeApiResult(() -> apartmentService.searchApartments(q, block, floor, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RESIDENT')")
    public ResponseEntity<ApiResult<ApartmentGetResponse>> detail(@PathVariable("id") UUID id) {
        return executeApiResult(() -> apartmentService.getApartment(id));
    }

    @PatchMapping("/{id}/owner")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<ApiResult<String>> transfer(@PathVariable("id") UUID id,
            @Valid @RequestBody com.hungthinh.hungthinh.models.dtos.apartment.ApartmentTransferRequest request) {
        return executeApiResult(() -> apartmentService.transfer(id, request));
    }

    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    @PostMapping
    public ResponseEntity<ApiResult<UUID>> createApartment(@Valid @RequestBody ApartmentCreateRequest request) {
        return executeApiResult(() -> apartmentService.createApartments(request));
    }

    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResult<String>> updateApartment(@PathVariable("id") UUID apartmentId, @Valid @RequestBody ApartmentUpdateRequest request) {
        return executeApiResult(() -> apartmentService.updateApartments(apartmentId, request));
    }

    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResult<String>> deleteApartment(@PathVariable("id") UUID apartmentId) {
        return executeApiResult(() -> apartmentService.deleteApartment(apartmentId));
    }
}
