package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.DeviceMapper;
import com.hungthinh.hungthinh.models.dtos.device.DeviceAlertResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.device.DeviceGetResponse;
import com.hungthinh.hungthinh.models.dtos.device.DeviceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.DeviceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.services.interfaces.IDeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceService implements IDeviceService {

    private static final int DEFAULT_WARRANTY_DAYS = 30;
    private static final int DEFAULT_MAINTENANCE_DAYS = 7;

    private final DeviceRepository deviceRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final DeviceMapper deviceMapper;
    private final Clock deviceClock;

    @Override
    @Transactional
    public ApiResult<UUID> createDevice(DeviceCreateRequest request) {
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin thiết bị");
        }
        String code = normalizeText(request.getDeviceCode());
        if (code == null) {
            throw new UserMessageException("Vui lòng nhập mã thiết bị");
        }
        code = code.toUpperCase(Locale.ROOT);
        if (code.length() > 50) {
            throw new UserMessageException("Mã thiết bị tối đa 50 ký tự");
        }

        if (deviceRepository.existsByDeviceCodeIgnoreCase(code)) {
            throw new UserMessageException("Mã thiết bị đã tồn tại");
        }

        Device device = deviceMapper.toEntity(request);
        device.setDeviceCode(code);
        normalizeAndValidate(device);
        try {
            deviceRepository.saveAndFlush(device);
        } catch (DataIntegrityViolationException exception) {
            // The database unique constraint also protects concurrent creates.
            throw new UserMessageException("Không thể tạo thiết bị do dữ liệu trùng hoặc không hợp lệ");
        }
        return ApiResult.success(device.getId(), "Thêm thiết bị thành công");
    }

    @Override
    public ApiResult<DeviceGetResponse> getDeviceById(UUID deviceId) {
        Device device = getDeviceOrThrow(deviceId);
        return ApiResult.success(toResponse(device, LocalDate.now(deviceClock),
                DEFAULT_WARRANTY_DAYS, DEFAULT_MAINTENANCE_DAYS), "Lấy thông tin thiết bị thành công");
    }

    @Override
    public ApiResult<List<DeviceGetResponse>> getDevices(String deviceType, String location, DeviceStatus status) {
        LocalDate today = LocalDate.now(deviceClock);
        List<DeviceGetResponse> devices = deviceRepository
                .search(normalizeText(deviceType), normalizeText(location), status)
                .stream()
                .map(device -> toResponse(device, today, DEFAULT_WARRANTY_DAYS, DEFAULT_MAINTENANCE_DAYS))
                .toList();
        return ApiResult.success(devices, "Lấy danh sách thiết bị thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> updateDevice(UUID deviceId, DeviceUpdateRequest request) {
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin thiết bị");
        }
        Device device = getDeviceOrThrow(deviceId);
        deviceMapper.updateEntity(request, device);
        normalizeAndValidate(device);
        try {
            deviceRepository.saveAndFlush(device);
        } catch (DataIntegrityViolationException exception) {
            throw new UserMessageException("Không thể cập nhật thiết bị do dữ liệu không hợp lệ");
        }
        return ApiResult.success(null, "Cập nhật thiết bị thành công");
    }

    @Override
    @Transactional
    public ApiResult<String> deleteDevice(UUID deviceId) {
        Device device = getDeviceOrThrow(deviceId);
        if (maintenanceRepository.existsByDeviceId(deviceId)) {
            throw new UserMessageException("Thiết bị đã có lịch sử bảo trì, không thể xóa. "
                    + "Vui lòng chuyển sang trạng thái INACTIVE");
        }
        try {
            deviceRepository.delete(device);
            deviceRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new UserMessageException("Không thể xóa thiết bị vì đang có dữ liệu liên quan");
        }
        return ApiResult.success(null, "Xóa thiết bị thành công");
    }

    @Override
    public ApiResult<DeviceAlertResponse> getDeviceAlerts(Integer warrantyDays, Integer maintenanceDays) {
        int warrantyWindow = validateWindow(warrantyDays, DEFAULT_WARRANTY_DAYS);
        int maintenanceWindow = validateWindow(maintenanceDays, DEFAULT_MAINTENANCE_DAYS);
        LocalDate today = LocalDate.now(deviceClock);

        List<DeviceGetResponse> warrantyAlerts = deviceRepository
                .findByWarrantyExpiryLessThanEqualAndStatusNot(
                        today.plusDays(warrantyWindow), DeviceStatus.INACTIVE)
                .stream()
                .map(device -> toResponse(device, today, warrantyWindow, maintenanceWindow))
                .sorted(Comparator.comparing(DeviceGetResponse::getWarrantyExpiry)
                        .thenComparing(DeviceGetResponse::getDeviceCode))
                .toList();
        LocalDate cutoff = today.plusDays(maintenanceWindow);
        List<DeviceGetResponse> maintenanceAlerts = deviceRepository
                .findMaintenanceAlertCandidates(List.of(DeviceStatus.INACTIVE, DeviceStatus.UNDER_MAINTENANCE))
                .stream()
                .map(device -> toResponse(device, today, warrantyWindow, maintenanceWindow))
                .filter(device -> device.getNextMaintenanceDate() != null)
                .filter(device -> !device.getNextMaintenanceDate().isAfter(cutoff))
                .sorted(Comparator.comparing(DeviceGetResponse::getNextMaintenanceDate)
                        .thenComparing(DeviceGetResponse::getDeviceCode))
                .toList();

        DeviceAlertResponse response = DeviceAlertResponse.builder()
                .asOfDate(today)
                .warrantyDays(warrantyWindow)
                .maintenanceDays(maintenanceWindow)
                .warrantyAlerts(warrantyAlerts)
                .maintenanceAlerts(maintenanceAlerts)
                .build();
        return ApiResult.success(response, "Lấy cảnh báo thiết bị thành công");
    }

    private Device getDeviceOrThrow(UUID id) {
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn thiết bị");
        }
        return deviceRepository.findById(id)
                .orElseThrow(() ->
                        new UserMessageException("Thiết bị không tồn tại"));
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    private void normalizeAndValidate(Device device) {
        device.setDeviceName(normalizeText(device.getDeviceName()));
        device.setDeviceType(normalizeText(device.getDeviceType()));
        device.setLocation(normalizeText(device.getLocation()));
        if (device.getDeviceName() == null) {
            throw new UserMessageException("Vui lòng nhập tên thiết bị");
        }
        if (device.getDeviceName().length() > 200
                || (device.getLocation() != null && device.getLocation().length() > 200)
                || (device.getDeviceType() != null && device.getDeviceType().length() > 100)) {
            throw new UserMessageException("Tên, vị trí hoặc loại thiết bị vượt quá độ dài cho phép");
        }
        if (device.getStatus() == null) {
            throw new UserMessageException("Vui lòng chọn trạng thái thiết bị");
        }
        if (device.getMaintenanceCycleDays() != null && device.getMaintenanceCycleDays() <= 0) {
            throw new UserMessageException("Chu kỳ bảo trì phải lớn hơn 0");
        }
        LocalDate today = LocalDate.now(deviceClock);
        LocalDate installationDate = device.getInstallationDate();
        if (installationDate != null && installationDate.isAfter(today)) {
            throw new UserMessageException("Ngày lắp đặt không được ở tương lai");
        }
        if (device.getLastMaintenanceDate() != null && device.getLastMaintenanceDate().isAfter(today)) {
            throw new UserMessageException("Ngày bảo trì gần nhất không được ở tương lai");
        }

        if (installationDate == null) {
            return;
        }

        if (device.getWarrantyExpiry() != null
                && device.getWarrantyExpiry().isBefore(installationDate)) {
            throw new UserMessageException(
                    "Ngày hết bảo hành không được trước ngày lắp đặt"
            );
        }

        if (device.getLastMaintenanceDate() != null
                && device.getLastMaintenanceDate().isBefore(installationDate)) {
            throw new UserMessageException(
                    "Ngày bảo trì gần nhất không được trước ngày lắp đặt"
            );
        }
    }

    private int validateWindow(Integer value, int defaultValue) {
        int window = value == null ? defaultValue : value;
        if (window < 0 || window > 365) {
            throw new UserMessageException("Số ngày cảnh báo phải từ 0 đến 365");
        }
        return window;
    }

    private LocalDate calculateNextMaintenanceDate(Device device) {
        Integer cycle = device.getMaintenanceCycleDays();
        if (cycle == null || cycle <= 0) {
            return null;
        }
        LocalDate base = device.getLastMaintenanceDate() != null
                ? device.getLastMaintenanceDate() : device.getInstallationDate();
        return base == null ? null : base.plusDays(cycle);
    }

    private DeviceGetResponse toResponse(Device device, LocalDate today, int warrantyDays, int maintenanceDays) {
        DeviceGetResponse response = deviceMapper.toResponse(device);
        if (device.getWarrantyExpiry() == null) {
            response.setWarrantyState("UNKNOWN");
        } else {
            long days = ChronoUnit.DAYS.between(today, device.getWarrantyExpiry());
            response.setDaysUntilWarrantyExpiry(days);
            response.setWarrantyState(days < 0 ? "EXPIRED" : days <= warrantyDays ? "EXPIRING_SOON" : "VALID");
        }

        LocalDate nextDate = calculateNextMaintenanceDate(device);
        response.setNextMaintenanceDate(nextDate);
        if (nextDate == null) {
            response.setMaintenanceState("UNKNOWN");
        } else {
            long days = ChronoUnit.DAYS.between(today, nextDate);
            response.setDaysUntilMaintenance(days);
            response.setMaintenanceState(days < 0 ? "OVERDUE" : days == 0 ? "DUE_TODAY"
                    : days <= maintenanceDays ? "DUE_SOON" : "NOT_DUE");
        }
        return response;
    }
}
