package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.MaintenanceMapper;
import com.hungthinh.hungthinh.models.dtos.financial.FinancialReportRequest;
import com.hungthinh.hungthinh.models.dtos.maintenance.*;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.bases.Maintenance;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.entities.enums.MaintenanceStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

    @Mock
    private MaintenanceRepository maintenances;
    @Mock
    private DeviceRepository devices;
    @Mock
    private UserRepository users;

    private MaintenanceService service;
    private User manager;
    private User technician;

    @BeforeEach
    void setUp() {
        service = new MaintenanceService(maintenances, devices, users,
                Mappers.getMapper(MaintenanceMapper.class), CLOCK);
        manager = user("manager", UserRole.MANAGER);
        technician = user("tech", UserRole.TECHNICIAN);
        authenticate(manager);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsScheduledJobWithValidatedTechnicianAndNoFinancialCost() {
        Device device = device();
        when(devices.findByIdForUpdate(device.getId())).thenReturn(Optional.of(device));
        when(users.findById(technician.getId())).thenReturn(Optional.of(technician));
        UUID id = UUID.randomUUID();
        when(maintenances.saveAndFlush(any())).thenAnswer(invocation -> {
            Maintenance maintenance = invocation.getArgument(0);
            maintenance.setId(id);
            return maintenance;
        });
        MaintenanceCreateRequest request = createRequest(device);
        request.setTechnicianId(technician.getId());

        var result = service.createMaintenance(request);

        assertTrue(result.isStatus());
        assertEquals(id, result.getData());
        ArgumentCaptor<Maintenance> saved = ArgumentCaptor.forClass(Maintenance.class);
        verify(maintenances).saveAndFlush(saved.capture());
        assertEquals(MaintenanceStatus.SCHEDULED, saved.getValue().getStatus());
        assertEquals("Bảo trì định kỳ", saved.getValue().getDescription());
        assertSame(technician, saved.getValue().getTechnician());
        assertSame(device, saved.getValue().getDevice());
        assertNull(saved.getValue().getCost());
        assertNull(saved.getValue().getCompletedDate());
        assertEquals(DeviceStatus.ACTIVE, device.getStatus());
    }

    @Test
    void scheduleMayBeUnassignedButCannotBeInPastOrForInactiveDevice() {
        Device device = device();
        when(devices.findByIdForUpdate(device.getId())).thenReturn(Optional.of(device));
        MaintenanceCreateRequest request = createRequest(device);
        assertTrue(service.createMaintenance(request).isStatus());
        request.setScheduledDate(TODAY.minusDays(1));
        assertThrows(UserMessageException.class, () -> service.createMaintenance(request));
        request.setScheduledDate(TODAY);
        device.setStatus(DeviceStatus.INACTIVE);
        assertThrows(UserMessageException.class, () -> service.createMaintenance(request));
        verify(maintenances, times(1)).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MANAGER", "RESIDENT", "ACCOUNTANT"})
    void assignmentRejectsNonTechnicianRole(UserRole role) {
        Maintenance maintenance = lockedJob(MaintenanceStatus.SCHEDULED);
        User wrongRole = user("wrong", role);
        when(users.findById(wrongRole.getId())).thenReturn(Optional.of(wrongRole));
        assertThrows(UserMessageException.class, () -> service.assignTechnician(maintenance.getId(),
                MaintenanceAssignRequest.builder().technicianId(wrongRole.getId()).build()));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    void validatesMissingRequestsAndReferences() {
        assertThrows(UserMessageException.class, () -> service.createMaintenance(null));
        assertThrows(UserMessageException.class, () -> service.createMaintenance(MaintenanceCreateRequest.builder().build()));
        assertThrows(UserMessageException.class, () -> service.updateMaintenance(UUID.randomUUID(), null));
        assertThrows(UserMessageException.class, () -> service.assignTechnician(UUID.randomUUID(), null));
        assertThrows(UserMessageException.class, () -> service.getMaintenance(null));
        assertThrows(UserMessageException.class, () -> service.getMaintenance(UUID.randomUUID()));
        assertThrows(UserMessageException.class, () -> service.createMaintenance(createRequest(device())));
        assertThrows(UserMessageException.class, () -> service.assignTechnician(UUID.randomUUID(),
                MaintenanceAssignRequest.builder().technicianId(technician.getId()).build()));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    void updateReplacesScheduleDetailsAndCanUnassignAnOverdueUnchangedSchedule() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.SCHEDULED);
        maintenance.setScheduledDate(TODAY.minusDays(5));
        maintenance.setNotes("old");
        var request = MaintenanceUpdateRequest.builder().description(" Nội dung mới ")
                .scheduledDate(maintenance.getScheduledDate()).build();

        assertTrue(service.updateMaintenance(maintenance.getId(), request).isStatus());

        assertEquals("Nội dung mới", maintenance.getDescription());
        assertNull(maintenance.getNotes());
        assertNull(maintenance.getTechnician());
        assertEquals(MaintenanceStatus.SCHEDULED, maintenance.getStatus());
        assertNotNull(maintenance.getDevice());
        request.setScheduledDate(TODAY.minusDays(2));
        assertThrows(UserMessageException.class, () -> service.updateMaintenance(maintenance.getId(), request));
    }

    @Test
    void managerCanReassignOpenJobToAnotherTechnician() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        User other = user("other", UserRole.TECHNICIAN);
        when(users.findById(other.getId())).thenReturn(Optional.of(other));
        assertTrue(service.assignTechnician(maintenance.getId(),
                MaintenanceAssignRequest.builder().technicianId(other.getId()).build()).isStatus());
        assertSame(other, maintenance.getTechnician());
    }

    @ParameterizedTest
    @EnumSource(value = MaintenanceStatus.class, names = {"COMPLETED", "CANCELLED"})
    void closedJobsCannotBeReassignedRescheduledOrReopened(MaintenanceStatus state) {
        Maintenance maintenance = lockedJob(state);
        assertThrows(UserMessageException.class, () -> service.assignTechnician(maintenance.getId(),
                MaintenanceAssignRequest.builder().technicianId(technician.getId()).build()));
        assertThrows(UserMessageException.class, () -> service.updateMaintenance(maintenance.getId(),
                MaintenanceUpdateRequest.builder().description("new").scheduledDate(TODAY).build()));
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(),
                progress(MaintenanceStatus.IN_PROGRESS, null)));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @CsvSource({"SCHEDULED,SCHEDULED", "SCHEDULED,COMPLETED", "IN_PROGRESS,SCHEDULED", "IN_PROGRESS,IN_PROGRESS"})
    void rejectsIllegalTransitions(MaintenanceStatus before, MaintenanceStatus after) {
        Maintenance maintenance = lockedJob(before);
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(), progress(after, "0")));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    void assignedTechnicianStartsJobAndDeviceIsLockedBeforeJob() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.SCHEDULED);
        maintenance.getDevice().setStatus(DeviceStatus.BROKEN);
        authenticate(technician);

        assertTrue(service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.IN_PROGRESS, null)).isStatus());

        assertEquals(MaintenanceStatus.IN_PROGRESS, maintenance.getStatus());
        assertEquals(DeviceStatus.BROKEN, maintenance.getPreviousDeviceStatus());
        assertEquals(DeviceStatus.UNDER_MAINTENANCE, maintenance.getDevice().getStatus());
        var order = inOrder(maintenances, devices);
        order.verify(maintenances).findDeviceIdById(maintenance.getId());
        order.verify(devices).findByIdForUpdate(maintenance.getDevice().getId());
        order.verify(maintenances).findByIdForUpdate(maintenance.getId());
        verify(devices).saveAndFlush(maintenance.getDevice());
    }

    @Test
    void startRequiresAssignmentAndRejectsConcurrentJob() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.SCHEDULED);
        maintenance.setTechnician(null);
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(),
                progress(MaintenanceStatus.IN_PROGRESS, null)));
        maintenance.setTechnician(technician);
        when(maintenances.existsByDeviceIdAndStatusAndIdNot(
                maintenance.getDevice().getId(), MaintenanceStatus.IN_PROGRESS, maintenance.getId())).thenReturn(true);
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(),
                progress(MaintenanceStatus.IN_PROGRESS, null)));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    void completingWithZeroCostSetsDateAndDeviceMaintenanceDate() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        maintenance.getDevice().setStatus(DeviceStatus.UNDER_MAINTENANCE);
        authenticate(technician);

        assertTrue(service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.COMPLETED, "0")).isStatus());

        assertEquals(MaintenanceStatus.COMPLETED, maintenance.getStatus());
        assertEquals(TODAY, maintenance.getCompletedDate());
        assertEquals(new BigDecimal("0.00"), maintenance.getCost());
        assertEquals(TODAY, maintenance.getDevice().getLastMaintenanceDate());
        assertEquals(DeviceStatus.ACTIVE, maintenance.getDevice().getStatus());
    }

    @ParameterizedTest
    @MethodSource("invalidCosts")
    void completingRejectsMissingNegativeOrUnrepresentableCost(BigDecimal cost) {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        var request = progress(MaintenanceStatus.COMPLETED, null);
        request.setCost(cost);
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(), request));
        verify(maintenances, never()).saveAndFlush(any());
    }

    static Stream<BigDecimal> invalidCosts() {
        return Stream.of(null, new BigDecimal("-0.01"), new BigDecimal("1.001"), new BigDecimal("10000000000000"));
    }

    @Test
    void completionDateCannotBeFutureOrBeforeInstallationAndDoesNotMoveLatestDateBackwards() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        var request = progress(MaintenanceStatus.COMPLETED, "10");
        request.setCompletedDate(TODAY.plusDays(1));
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(), request));
        request.setCompletedDate(maintenance.getDevice().getInstallationDate().minusDays(1));
        assertThrows(UserMessageException.class, () -> service.updateStatus(maintenance.getId(), request));
        maintenance.getDevice().setLastMaintenanceDate(TODAY);
        request.setCompletedDate(TODAY.minusDays(1));
        assertTrue(service.updateStatus(maintenance.getId(), request).isStatus());
        assertEquals(TODAY, maintenance.getDevice().getLastMaintenanceDate());
        assertEquals(TODAY.minusDays(1), maintenance.getCompletedDate());
    }

    @Test
    void cancellationRestoresBrokenDeviceAndDoesNotChangeLastMaintenanceDate() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        maintenance.setPreviousDeviceStatus(DeviceStatus.BROKEN);
        maintenance.getDevice().setStatus(DeviceStatus.UNDER_MAINTENANCE);
        maintenance.getDevice().setLastMaintenanceDate(TODAY.minusDays(100));

        service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.CANCELLED, null));

        assertEquals(DeviceStatus.BROKEN, maintenance.getDevice().getStatus());
        assertEquals(TODAY.minusDays(100), maintenance.getDevice().getLastMaintenanceDate());
        assertNull(maintenance.getCompletedDate());
    }

    @Test
    void otherInProgressWorkKeepsDeviceUnderMaintenance() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        maintenance.getDevice().setStatus(DeviceStatus.UNDER_MAINTENANCE);
        when(maintenances.existsByDeviceIdAndStatusAndIdNot(
                maintenance.getDevice().getId(), MaintenanceStatus.IN_PROGRESS, maintenance.getId())).thenReturn(true);
        service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.COMPLETED, "10"));
        assertEquals(DeviceStatus.UNDER_MAINTENANCE, maintenance.getDevice().getStatus());
    }

    @Test
    void completingDoesNotOverrideManuallyDeactivatedDevice() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        maintenance.getDevice().setStatus(DeviceStatus.INACTIVE);
        service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.COMPLETED, "10"));
        assertEquals(DeviceStatus.INACTIVE, maintenance.getDevice().getStatus());
    }

    @Test
    void technicianCannotAccessOrUpdateAnotherTechniciansJobOrCancelOwnJob() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.SCHEDULED);
        authenticate(user("other", UserRole.TECHNICIAN));
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(maintenance.getId(),
                progress(MaintenanceStatus.IN_PROGRESS, null)));
        when(maintenances.findWithDetailsById(maintenance.getId())).thenReturn(Optional.of(maintenance));
        assertThrows(AccessDeniedException.class, () -> service.getMaintenance(maintenance.getId()));
        authenticate(technician);
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(maintenance.getId(),
                progress(MaintenanceStatus.CANCELLED, null)));
        assertThrows(AccessDeniedException.class, () -> service.updateCost(maintenance.getId(),
                MaintenanceCostUpdateRequest.builder().cost(BigDecimal.ZERO).build()));
        verify(maintenances, never()).saveAndFlush(any());
    }

    @Test
    void technicianListIsAlwaysRestrictedToOwnIdAndOtherIdIsForbidden() {
        authenticate(technician);
        assertTrue(service.getMaintenances(null, null, null, null, null).getData().isEmpty());
        verify(maintenances).search(null, technician.getId(), null, null, null);
        assertThrows(AccessDeniedException.class, () -> service.getMaintenances(null, UUID.randomUUID(), null, null, null));
    }

    @Test
    void managerCanFilterAllJobsAndReadMappedDeviceAndTechnicianFields() {
        Maintenance maintenance = job(MaintenanceStatus.SCHEDULED);
        when(maintenances.search(maintenance.getDevice().getId(), technician.getId(), MaintenanceStatus.SCHEDULED,
                TODAY, TODAY.plusDays(10))).thenReturn(List.of(maintenance));
        var response = service.getMaintenances(maintenance.getDevice().getId(), technician.getId(),
                MaintenanceStatus.SCHEDULED, TODAY, TODAY.plusDays(10)).getData().getFirst();
        assertEquals(maintenance.getDevice().getDeviceCode(), response.getDeviceCode());
        assertEquals(technician.getUsername(), response.getTechnicianUsername());
        assertEquals("Đã lên lịch", response.getStatusDisplay());
        assertThrows(UserMessageException.class, () -> service.getMaintenances(null, null, null, TODAY.plusDays(1), TODAY));
    }

    @Test
    void technicianDropdownDoesNotExposePasswords() {
        when(users.findByRoleOrderByUsernameAsc(UserRole.TECHNICIAN)).thenReturn(List.of(technician));
        var response = service.getTechnicians().getData().getFirst();
        assertEquals(technician.getId(), response.id());
        assertEquals(technician.getUsername(), response.username());
    }

    @Test
    void completionAndCostCorrectionFeedFinancialReportWithoutChangingCompletionDate() {
        Maintenance maintenance = lockedJob(MaintenanceStatus.IN_PROGRESS);
        when(maintenances.findByStatusAndCompletedDateGreaterThanEqualAndCompletedDateLessThan(
                MaintenanceStatus.COMPLETED, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)))
                .thenAnswer(invocation -> maintenance.getStatus() == MaintenanceStatus.COMPLETED
                        ? List.of(maintenance) : List.of());
        FinancialService financial = new FinancialService(mock(InvoiceRepository.class), mock(PaymentRepository.class), maintenances, com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
        FinancialReportRequest reportRequest = FinancialReportRequest.builder().month(12).year(2026).build();
        assertEquals(0, financial.generateFinancialReport(reportRequest).getData().getMaintenanceExpense().signum());

        service.updateStatus(maintenance.getId(), progress(MaintenanceStatus.COMPLETED, "125.50"));
        assertEquals(new BigDecimal("125.50"), financial.generateFinancialReport(reportRequest).getData().getMaintenanceExpense());
        service.updateCost(maintenance.getId(), MaintenanceCostUpdateRequest.builder().cost(new BigDecimal("250")).build());
        assertEquals(new BigDecimal("250.00"), financial.generateFinancialReport(reportRequest).getData().getMaintenanceExpense());
        assertEquals(TODAY, maintenance.getCompletedDate());
        assertEquals(TODAY, maintenance.getDevice().getLastMaintenanceDate());
    }

    @Test
    void unauthenticatedAndUnrelatedRolesCannotCallService() {
        authenticate(user("resident", UserRole.RESIDENT));
        assertThrows(AccessDeniedException.class, () -> service.getMaintenances(null, null, null, null, null));
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.getMaintenances(null, null, null, null, null));
        verifyNoInteractions(maintenances, devices);
    }

    private Maintenance lockedJob(MaintenanceStatus status) {
        Maintenance maintenance = job(status);
        when(maintenances.findDeviceIdById(maintenance.getId())).thenReturn(Optional.of(maintenance.getDevice().getId()));
        when(devices.findByIdForUpdate(maintenance.getDevice().getId())).thenReturn(Optional.of(maintenance.getDevice()));
        when(maintenances.findByIdForUpdate(maintenance.getId())).thenReturn(Optional.of(maintenance));
        return maintenance;
    }

    private Maintenance job(MaintenanceStatus status) {
        Maintenance maintenance = new Maintenance();
        maintenance.setId(UUID.randomUUID());
        maintenance.setDevice(device());
        maintenance.setTechnician(technician);
        maintenance.setDescription("Bảo trì định kỳ");
        maintenance.setScheduledDate(TODAY);
        maintenance.setStatus(status);
        return maintenance;
    }

    private Device device() {
        Device device = new Device();
        device.setId(UUID.randomUUID());
        device.setDeviceCode("TM-01");
        device.setDeviceName("Thang máy 1");
        device.setInstallationDate(TODAY.minusYears(1));
        return device;
    }

    private MaintenanceCreateRequest createRequest(Device device) {
        return MaintenanceCreateRequest.builder().deviceId(device.getId()).description(" Bảo trì định kỳ ")
                .scheduledDate(TODAY).build();
    }

    private MaintenanceStatusUpdateRequest progress(MaintenanceStatus status, String cost) {
        return MaintenanceStatusUpdateRequest.builder().status(status)
                .cost(cost == null ? null : new BigDecimal(cost)).build();
    }

    private User user(String name, UserRole role) {
        User user = User.builder().username(name).role(role).password("must-not-be-returned").build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), "", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        lenient().when(users.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
    }
}
