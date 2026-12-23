package com.hungthinh.hungthinh.services.interfaces;

import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.OutstandingReportResponse;
import com.hungthinh.hungthinh.models.dtos.financial.YearlyFinancialReportResponse;
import com.hungthinh.hungthinh.models.global.ApiResult;

public interface IFinancialService {
    ApiResult<FinancialReportResponse> generateFinancialReport(FinancialReportRequest request);

    ApiResult<OutstandingReportResponse> getOutstandingReport(String block);

    ApiResult<YearlyFinancialReportResponse> getYearlyFinancialReport(Integer year, String block);
}
