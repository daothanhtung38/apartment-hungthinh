package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.MaintenanceMapper;
import com.hungthinh.hungthinh.models.dtos.maintenance.*;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.DeviceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import com.hungthinh.hungthinh.services.interfaces.IMaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MaintenanceService implements IMaintenanceService {

    private final MaintenanceRepository maintenanceRepository;
    private final DeviceRepository deviceRepository;
    private final UserRepository userRepository;
    private final MaintenanceMapper maintenanceMapper;
    private final Clock deviceClock;

    @Override
    @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<UUID> createMaintenance(MaintenanceCreateRequest request) {
        requireManager();
        if (request == null || request.getDeviceId() == null) {
            throw new UserMessageException("Vui lòng chọn thiết bị");
        }
        Device device = lockDevice(request.getDeviceId());
        if (device.getStatus() == DeviceStatus.INACTIVE) {
            throw new UserMessageException("Không thể lập lịch cho thiết bị INACTIVE");
        }
        Maintenance maintenance = maintenanceMapper.toEntity(request);
        maintenance.setDevice(device);
        maintenance.setTechnician(findTechnician(request.getTechnicianId()));
        normalizeDetails(maintenance);
        validateSchedule(maintenance, null);
        maintenanceRepository.saveAndFlush(maintenance);
        return ApiResult.success(maintenance.getId(), "Lập lịch bảo trì thành công");
    }

    @Override
    public ApiResult<MaintenanceGetResponse> getMaintenance(UUID id) {
        User actor = currentUser();
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn lịch bảo trì");
        }
        Maintenance maintenance = maintenanceRepository.findWithDetailsById(id)
                .orElseThrow(() -> new UserMessageException("Lịch bảo trì không tồn tại"));
        requireAssignedOrManager(actor, maintenance);
        return ApiResult.success(maintenanceMapper.toResponse(maintenance), "Lấy thông tin bảo trì thành công");
    }

    @Override
    public ApiResult<List<MaintenanceGetResponse>> getMaintenances(UUID deviceId, UUID technicianId,
            MaintenanceStatus status, LocalDate fromDate, LocalDate toDate) {
        User actor = currentUser();
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new UserMessageException("Ngày bắt đầu không được sau ngày kết thúc");
        }
        if (actor.getRole() == UserRole.TECHNICIAN) {
            if (technicianId != null && !technicianId.equals(actor.getId())) {
                throw new AccessDeniedException("Chỉ được xem công việc được phân công");
            }
            technicianId = actor.getId();
        }
        List<MaintenanceGetResponse> response = maintenanceRepository
                .search(deviceId, technicianId, status, fromDate, toDate)
                .stream().map(maintenanceMapper::toResponse).toList();
        return ApiResult.success(response, "Lấy danh sách bảo trì thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> updateMaintenance(UUID id, MaintenanceUpdateRequest request) {
        requireManager();
        if (request == null) {
            throw new UserMessageException("Vui lòng cung cấp thông tin bảo trì");
        }
        Maintenance maintenance = lockMaintenance(id);
        if (maintenance.getStatus() != MaintenanceStatus.SCHEDULED) {
            throw new UserMessageException("Chỉ được sửa lịch bảo trì ở trạng thái SCHEDULED");
        }
        LocalDate previousDate = maintenance.getScheduledDate();
        maintenanceMapper.updateEntity(request, maintenance);
        maintenance.setTechnician(findTechnician(request.getTechnicianId()));
        normalizeDetails(maintenance);
        validateSchedule(maintenance, previousDate);
        maintenanceRepository.saveAndFlush(maintenance);
        return ApiResult.success(null, "Cập nhật lịch bảo trì thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> assignTechnician(UUID id, MaintenanceAssignRequest request) {
        requireManager();
        if (request == null || request.getTechnicianId() == null) {
            throw new UserMessageException("Vui lòng chọn kỹ thuật viên");
        }
        Maintenance maintenance = lockMaintenance(id);
        requireOpen(maintenance);
        maintenance.setTechnician(findTechnician(request.getTechnicianId()));
        maintenanceRepository.saveAndFlush(maintenance);
        return ApiResult.success(null, "Phân công kỹ thuật viên thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> updateStatus(UUID id, MaintenanceStatusUpdateRequest request) {
        User actor = currentUser();
        if (request == null || request.getStatus() == null) {
            throw new UserMessageException("Vui lòng chọn trạng thái bảo trì");
        }
        Maintenance maintenance = lockMaintenance(id);
        requireAssignedOrManager(actor, maintenance);
        requireOpen(maintenance);
        MaintenanceStatus previous = maintenance.getStatus();
        MaintenanceStatus next = request.getStatus();
        if (previous == next || next == MaintenanceStatus.SCHEDULED
                || (previous == MaintenanceStatus.SCHEDULED && next == MaintenanceStatus.COMPLETED)) {
            throw new UserMessageException("Chuyển trạng thái bảo trì không hợp lệ");
        }
        if (next == MaintenanceStatus.CANCELLED && actor.getRole() == UserRole.TECHNICIAN) {
            throw new AccessDeniedException("Chỉ quản lý được hủy công việc bảo trì");
        }
        if (request.getCompletedDate() != null && next != MaintenanceStatus.COMPLETED) {
            throw new UserMessageException("Chỉ nhập ngày hoàn thành khi chuyển sang COMPLETED");
        }
        if (request.getCost() != null) {
            maintenance.setCost(validateCost(request.getCost()));
        }
        if (request.getNotes() != null) {
            maintenance.setNotes(normalizeText(request.getNotes()));
            validateLength(maintenance.getNotes(), 500, "Ghi chú tối đa 500 ký tự");
        }

        Device device = maintenance.getDevice();
        if (next == MaintenanceStatus.IN_PROGRESS) {
            startMaintenance(maintenance);
        } else if (next == MaintenanceStatus.COMPLETED) {
            maintenance.setCost(validateCost(maintenance.getCost()));
            LocalDate completedDate = request.getCompletedDate() == null
                    ? LocalDate.now(deviceClock) : request.getCompletedDate();
            if (completedDate.isAfter(LocalDate.now(deviceClock))
                    || (device.getInstallationDate() != null
                        && completedDate.isBefore(device.getInstallationDate()))) {
                throw new UserMessageException("Ngày hoàn thành không hợp lệ");
            }
            maintenance.setCompletedDate(completedDate);
            maintenance.setAllocatedBlockId(device.getBuildingBlockId());
            if (device.getLastMaintenanceDate() == null
                    || completedDate.isAfter(device.getLastMaintenanceDate())) {
                device.setLastMaintenanceDate(completedDate);
            }
        }

        maintenance.setStatus(next);
        maintenanceRepository.saveAndFlush(maintenance);
        if (previous == MaintenanceStatus.IN_PROGRESS) {
            restoreDeviceStatus(maintenance, next);
        }
        if (previous == MaintenanceStatus.IN_PROGRESS || next == MaintenanceStatus.IN_PROGRESS) {
            deviceRepository.saveAndFlush(device);
        }
        return ApiResult.success(null, "Cập nhật tiến độ bảo trì thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"financial"})
    public ApiResult<String> updateCost(UUID id, MaintenanceCostUpdateRequest request) {
        requireManager();
        BigDecimal cost = validateCost(request == null ? null : request.getCost());
        Maintenance maintenance = lockMaintenance(id);
        if (maintenance.getStatus() != MaintenanceStatus.IN_PROGRESS
                && maintenance.getStatus() != MaintenanceStatus.COMPLETED) {
            throw new UserMessageException("Chỉ cập nhật chi phí công việc đang thực hiện hoặc đã hoàn thành");
        }
        maintenance.setCost(cost);
        maintenanceRepository.saveAndFlush(maintenance);
        return ApiResult.success(null, "Cập nhật chi phí bảo trì thành công");
    }

    @Override
    public ApiResult<List<MaintenanceTechnicianResponse>> getTechnicians() {
        requireManager();
        List<MaintenanceTechnicianResponse> technicians = userRepository
                .findByRoleOrderByUsernameAsc(UserRole.TECHNICIAN).stream()
                .map(user -> new MaintenanceTechnicianResponse(user.getId(), user.getUsername())).toList();
        return ApiResult.success(technicians, "Lấy danh sách kỹ thuật viên thành công");
    }

    private void startMaintenance(Maintenance maintenance) {
        Device device = maintenance.getDevice();
        if (maintenance.getTechnician() == null || maintenance.getTechnician().getRole() != UserRole.TECHNICIAN) {
            throw new UserMessageException("Cần phân công kỹ thuật viên hợp lệ trước khi bắt đầu");
        }
        if (device.getStatus() == DeviceStatus.INACTIVE || device.getStatus() == DeviceStatus.UNDER_MAINTENANCE
                || maintenanceRepository.existsByDeviceIdAndStatusAndIdNot(
                    device.getId(), MaintenanceStatus.IN_PROGRESS, maintenance.getId())) {
            throw new UserMessageException("Thiết bị ngừng hoạt động hoặc đang có công việc bảo trì khác");
        }
        maintenance.setPreviousDeviceStatus(device.getStatus());
        device.setStatus(DeviceStatus.UNDER_MAINTENANCE);
    }

    private void restoreDeviceStatus(Maintenance maintenance, MaintenanceStatus next) {
        Device device = maintenance.getDevice();
        boolean otherWorkInProgress = maintenanceRepository.existsByDeviceIdAndStatusAndIdNot(
                device.getId(), MaintenanceStatus.IN_PROGRESS, maintenance.getId());
        if (otherWorkInProgress || device.getStatus() != DeviceStatus.UNDER_MAINTENANCE) {
            return;
        }
        DeviceStatus previous = maintenance.getPreviousDeviceStatus();
        device.setStatus(next == MaintenanceStatus.COMPLETED ? DeviceStatus.ACTIVE
                : previous == null || previous == DeviceStatus.UNDER_MAINTENANCE ? DeviceStatus.BROKEN : previous);
    }

    private Device lockDevice(UUID id) {
        return deviceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserMessageException("Thiết bị không tồn tại"));
    }

    private Maintenance lockMaintenance(UUID id) {
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn lịch bảo trì");
        }
        // Always lock the device before its job, serializing concurrent starts,
        // completions and assignments without loading a stale job before locking.
        UUID deviceId = maintenanceRepository.findDeviceIdById(id)
                .orElseThrow(() -> new UserMessageException("Lịch bảo trì không tồn tại"));
        lockDevice(deviceId);
        return maintenanceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserMessageException("Lịch bảo trì không tồn tại"));
    }

    private User findTechnician(UUID id) {
        if (id == null) {
            return null;
        }
        User technician = userRepository.findById(id)
                .orElseThrow(() -> new UserMessageException("Kỹ thuật viên không tồn tại"));
        if (technician.getRole() != UserRole.TECHNICIAN) {
            throw new UserMessageException("Người được phân công phải có vai trò TECHNICIAN");
        }
        return technician;
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.MANAGER
                && user.getRole() != UserRole.TECHNICIAN) {
            throw new AccessDeniedException("Không có quyền quản lý bảo trì");
        }
        return user;
    }

    private void requireManager() {
        if (currentUser().getRole() == UserRole.TECHNICIAN) {
            throw new AccessDeniedException("Chỉ quản trị viên hoặc quản lý được thực hiện thao tác này");
        }
    }

    private void requireAssignedOrManager(User actor, Maintenance maintenance) {
        if (actor.getRole() == UserRole.TECHNICIAN
                && (maintenance.getTechnician() == null
                    || !Objects.equals(actor.getId(), maintenance.getTechnician().getId()))) {
            throw new AccessDeniedException("Chỉ được thao tác công việc được phân công");
        }
    }

    private void requireOpen(Maintenance maintenance) {
        if (maintenance.getStatus() == MaintenanceStatus.COMPLETED
                || maintenance.getStatus() == MaintenanceStatus.CANCELLED) {
            throw new UserMessageException("Công việc đã đóng, không thể thay đổi lịch hoặc tiến độ");
        }
    }

    private void normalizeDetails(Maintenance maintenance) {
        maintenance.setDescription(normalizeText(maintenance.getDescription()));
        maintenance.setMaintenanceType(normalizeText(maintenance.getMaintenanceType()));
        maintenance.setNotes(normalizeText(maintenance.getNotes()));
        if (maintenance.getDescription() == null) {
            throw new UserMessageException("Vui lòng nhập nội dung bảo trì");
        }
        validateLength(maintenance.getDescription(), 5000, "Nội dung bảo trì tối đa 5000 ký tự");
        validateLength(maintenance.getMaintenanceType(), 50, "Loại bảo trì tối đa 50 ký tự");
        validateLength(maintenance.getNotes(), 500, "Ghi chú tối đa 500 ký tự");
    }

    private void validateSchedule(Maintenance maintenance, LocalDate previousDate) {
        LocalDate date = maintenance.getScheduledDate();
        if (date == null || (date.isBefore(LocalDate.now(deviceClock)) && !date.equals(previousDate))
                || (maintenance.getDevice().getInstallationDate() != null
                    && date.isBefore(maintenance.getDevice().getInstallationDate()))) {
            throw new UserMessageException("Ngày lập lịch bảo trì không hợp lệ");
        }
    }

    private BigDecimal validateCost(BigDecimal cost) {
        if (cost == null || cost.signum() < 0) {
            throw new UserMessageException("Vui lòng nhập chi phí bảo trì không âm, nhập 0 nếu miễn phí");
        }
        try {
            BigDecimal normalized = cost.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() <= 15) {
                return normalized;
            }
        } catch (ArithmeticException exception) {
            // Reject values that would silently round when saved to numeric(15,2).
        }
        throw new UserMessageException("Chi phí tối đa 13 chữ số nguyên và 2 chữ số thập phân");
    }

    private void validateLength(String value, int max, String message) {
        if (value != null && value.length() > max) {
            throw new UserMessageException(message);
        }
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
