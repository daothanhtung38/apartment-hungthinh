package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentCreateRequest;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentGetResponse;
import com.hungthinh.hungthinh.models.dtos.apartment.ApartmentUpdateRequest;
import com.hungthinh.hungthinh.models.global.ApiResult;

import java.util.List;
import java.util.UUID;

public interface IApartmentService {
    ApiResult<ApartmentGetResponse> getApartment(UUID id);
    ApiResult<String> transfer(UUID id, com.hungthinh.hungthinh.models.dtos.apartment.ApartmentTransferRequest request);
    ApiResult<com.hungthinh.hungthinh.models.global.PageResponse<ApartmentGetResponse>> searchApartments(String q, String block,
            Integer floor, com.hungthinh.hungthinh.models.entities.enums.ApartmentStarus status, org.springframework.data.domain.Pageable pageable);
    ApiResult<List<ApartmentGetResponse>> getApartments();
    ApiResult<UUID> createApartments(ApartmentCreateRequest request);
    ApiResult<String> updateApartments(UUID apartmentId, ApartmentUpdateRequest request);
    ApiResult<String> deleteApartment(UUID apartmentId);
}
