package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.payment.*;
import com.hungthinh.hungthinh.models.entities.enums.SePayEventStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.models.global.PageResponse;
import org.springframework.data.domain.Pageable;

public interface ISePayService {
    ApiResult<SePayQrResponse> createQr(String invoiceNumber, SePayQrRequest request);
    void receive(SePayWebhookRequest request);
    ApiResult<PageResponse<SePayEventResponse>> getEvents(SePayEventStatus status, Pageable pageable);
}
