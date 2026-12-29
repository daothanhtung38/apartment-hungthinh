package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.DeviceMapper;
import com.hungthinh.hungthinh.models.dtos.device.DeviceCreateRequest;
import com.hungthinh.hungthinh.models.dtos.device.DeviceUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.repositories.DeviceRepository;
import com.hungthinh.hungthinh.repositories.MaintenanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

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
class DeviceServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-22T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private MaintenanceRepository maintenanceRepository;

    private DeviceService service;

    @BeforeEach
    void setUp() {
        service = new DeviceService(deviceRepository, maintenanceRepository,
                Mappers.getMapper(DeviceMapper.class), CLOCK);
    }

    @Test
    void createNormalizesFieldsDefaultsStatusAndReturnsSavedId() {
        UUID id = UUID.randomUUID();
        DeviceCreateRequest request = createRequest();
        request.setDeviceCode(" tm-a-01 ");
        request.setDeviceName(" Thang máy 1 ");
        request.setDeviceType(" Thang máy ");
        request.setLocation(" Block A ");
        when(deviceRepository.saveAndFlush(any(Device.class))).thenAnswer(invocation -> {
            Device device = invocation.getArgument(0);
            device.setId(id);
            return device;
        });

        var result = service.createDevice(request);

        assertTrue(result.isStatus());
        assertEquals(id, result.getData());
        ArgumentCaptor<Device> saved = ArgumentCaptor.forClass(Device.class);
        verify(deviceRepository).saveAndFlush(saved.capture());
        Device device = saved.getValue();
        assertNull(device.getDeviceCode()); // Filled by the persistence lifecycle, never by client input.
        assertEquals("Thang máy 1", device.getDeviceName());
        assertEquals("Thang máy", device.getDeviceType());
        assertEquals("Block A", device.getLocation());
        assertEquals(DeviceStatus.ACTIVE, device.getStatus());
        assertNotNull(device.getCreateTime());
        verify(deviceRepository, never()).existsByDeviceCodeIgnoreCase(anyString());
    }

    @ParameterizedTest
    @EnumSource(DeviceStatus.class)
    void createPreservesExplicitStatus(DeviceStatus status) {
        DeviceCreateRequest request = createRequest();
        request.setStatus(status);

        service.createDevice(request);

        verify(deviceRepository).saveAndFlush(argThat(device -> device.getStatus() == status));
    }

    @Test
    void createDoesNotRequireClientCodeAndIgnoresLegacyInput() {
        DeviceCreateRequest request = createRequest();
        request.setDeviceCode(null);
        assertTrue(service.createDevice(request).isStatus());
        request.setDeviceCode("CLIENT-CANNOT-CHOOSE-THIS");
        assertTrue(service.createDevice(request).isStatus());
        verify(deviceRepository, times(2)).saveAndFlush(argThat(device -> device.getDeviceCode() == null));
        verify(deviceRepository, never()).existsByDeviceCodeIgnoreCase(anyString());
    }

    @Test
    void concurrentDuplicateIsTranslatedToUserError() {
        when(deviceRepository.saveAndFlush(any(Device.class)))
                .thenThrow(new DataIntegrityViolationException("unique violation"));

        assertThrows(UserMessageException.class, () -> service.createDevice(createRequest()));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void createRejectsInvalidDataEvenWhenCalledOutsideController(DeviceCreateRequest request) {
        assertThrows(UserMessageException.class, () -> service.createDevice(request));
        verify(deviceRepository, never()).saveAndFlush(any());
    }

    static Stream<DeviceCreateRequest> invalidRequests() {
        DeviceCreateRequest missingName = createRequest();
        missingName.setDeviceName(" ");
        DeviceCreateRequest longType = createRequest();
        longType.setDeviceType("A".repeat(101));
        DeviceCreateRequest zeroCycle = createRequest();
        zeroCycle.setMaintenanceCycleDays(0);
        DeviceCreateRequest negativeCycle = createRequest();
        negativeCycle.setMaintenanceCycleDays(-1);
        DeviceCreateRequest futureInstallation = createRequest();
        futureInstallation.setInstallationDate(TODAY.plusDays(1));
        DeviceCreateRequest futureMaintenance = createRequest();
        futureMaintenance.setLastMaintenanceDate(TODAY.plusDays(1));
        DeviceCreateRequest warrantyBeforeInstallation = createRequest();
        warrantyBeforeInstallation.setWarrantyExpiry(LocalDate.of(2025, 12, 31));
        DeviceCreateRequest maintenanceBeforeInstallation = createRequest();
        maintenanceBeforeInstallation.setLastMaintenanceDate(LocalDate.of(2025, 12, 31));
        return Stream.of(null, missingName, longType, zeroCycle, negativeCycle,
                futureInstallation, futureMaintenance, warrantyBeforeInstallation, maintenanceBeforeInstallation);
    }

    @Test
    void expiredWarrantyIsAllowedAndBlankOptionalFieldsBecomeNull() {
        DeviceCreateRequest request = createRequest();
        request.setWarrantyExpiry(TODAY.minusDays(1));
        request.setLocation(" ");
        request.setDeviceType(" ");

        service.createDevice(request);

        verify(deviceRepository).saveAndFlush(argThat(device ->
                device.getLocation() == null && device.getDeviceType() == null
                        && device.getWarrantyExpiry().equals(TODAY.minusDays(1))));
    }

    @Test
    void putUpdatesEditableFieldsClearsOptionalsAndPreservesIdentityAndAuditFields() {
        Device device = device("TM-A-01");
        device.setLocation("Block A");
        device.setDeviceType("Thang máy");
        device.setWarrantyExpiry(TODAY.plusDays(5));
        device.setMaintenanceCycleDays(30);
        device.setLastMaintenanceDate(TODAY.minusDays(30));
        var created = device.getCreateTime();
        var modified = device.getLastModifiedTime();
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));
        DeviceUpdateRequest request = DeviceUpdateRequest.builder()
                .deviceName(" Tên mới ").status(DeviceStatus.BROKEN).build();

        var result = service.updateDevice(device.getId(), request);

        assertTrue(result.isStatus());
        assertEquals("TM-A-01", device.getDeviceCode());
        assertEquals("Tên mới", device.getDeviceName());
        assertEquals(DeviceStatus.BROKEN, device.getStatus());
        assertNull(device.getLocation());
        assertNull(device.getDeviceType());
        assertNull(device.getWarrantyExpiry());
        assertNull(device.getInstallationDate());
        assertNull(device.getMaintenanceCycleDays());
        assertNull(device.getLastMaintenanceDate());
        assertEquals(created, device.getCreateTime());
        assertEquals(modified, device.getLastModifiedTime());
        verify(deviceRepository).saveAndFlush(device);
    }

    @Test
    void updateRequiresStatusAndValidDates() {
        Device device = device("TM-A-01");
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));
        DeviceUpdateRequest request = DeviceUpdateRequest.builder().deviceName("Tên mới").build();
        assertThrows(UserMessageException.class, () -> service.updateDevice(device.getId(), request));
        request.setStatus(DeviceStatus.ACTIVE);
        request.setInstallationDate(TODAY);
        request.setWarrantyExpiry(TODAY.minusDays(1));
        assertThrows(UserMessageException.class, () -> service.updateDevice(device.getId(), request));
        verify(deviceRepository, never()).saveAndFlush(any());
    }

    @Test
    void missingDeviceIsRejectedForGetUpdateAndDelete() {
        UUID id = UUID.randomUUID();
        assertThrows(UserMessageException.class, () -> service.getDeviceById(id));
        assertThrows(UserMessageException.class, () -> service.updateDevice(id,
                DeviceUpdateRequest.builder().deviceName("Tên mới").status(DeviceStatus.ACTIVE).build()));
        assertThrows(UserMessageException.class, () -> service.deleteDevice(id));
        assertThrows(UserMessageException.class, () -> service.getDeviceById(null));
        assertThrows(UserMessageException.class, () -> service.updateDevice(id, null));
        verify(deviceRepository, never()).saveAndFlush(any());
        verify(deviceRepository, never()).delete(any(Device.class));
    }

    @Test
    void deleteWithoutHistoryFlushesDeletion() {
        Device device = device("TM-A-01");
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));

        assertTrue(service.deleteDevice(device.getId()).isStatus());

        var order = inOrder(deviceRepository, maintenanceRepository);
        order.verify(deviceRepository).findById(device.getId());
        order.verify(maintenanceRepository).existsByDeviceId(device.getId());
        order.verify(deviceRepository).delete(device);
        order.verify(deviceRepository).flush();
    }

    @Test
    void deleteWithMaintenanceHistoryIsBlocked() {
        Device device = device("TM-A-01");
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));
        when(maintenanceRepository.existsByDeviceId(device.getId())).thenReturn(true);

        assertThrows(UserMessageException.class, () -> service.deleteDevice(device.getId()));

        verify(deviceRepository, never()).delete(any(Device.class));
    }

    @Test
    void foreignKeyFailureDuringDeleteIsTranslatedToUserError() {
        Device device = device("TM-A-01");
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));
        doThrow(new DataIntegrityViolationException("foreign key")).when(deviceRepository).flush();

        assertThrows(UserMessageException.class, () -> service.deleteDevice(device.getId()));
    }

    @Test
    void searchCombinesNormalizedFiltersAndAddsDerivedFields() {
        Device device = device("CAM-01");
        when(deviceRepository.search("Camera", "Sảnh", DeviceStatus.ACTIVE)).thenReturn(List.of(device));

        var result = service.getDevices(" Camera ", " Sảnh ", DeviceStatus.ACTIVE);

        assertTrue(result.isStatus());
        assertEquals(1, result.getData().size());
        assertEquals("CAM-01", result.getData().getFirst().getDeviceCode());
        assertEquals("Hoạt động", result.getData().getFirst().getStatusDisplay());
        assertEquals("UNKNOWN", result.getData().getFirst().getWarrantyState());
        assertEquals("UNKNOWN", result.getData().getFirst().getMaintenanceState());
        assertNull(result.getData().getFirst().getNextMaintenanceDate());
        assertTrue(service.getDevices(" ", "", null).getData().isEmpty());
        verify(deviceRepository).search(null, null, null);
    }

    @ParameterizedTest
    @CsvSource({"-1, EXPIRED", "0, EXPIRING_SOON", "30, EXPIRING_SOON", "31, VALID"})
    void warrantyBoundariesUseVietnamCalendarDate(int offset, String state) {
        Device device = device("CAM-01");
        device.setWarrantyExpiry(TODAY.plusDays(offset));
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));

        var response = service.getDeviceById(device.getId()).getData();

        assertEquals(state, response.getWarrantyState());
        assertEquals((long) offset, response.getDaysUntilWarrantyExpiry());
    }

    @ParameterizedTest
    @CsvSource({"-1, OVERDUE", "0, DUE_TODAY", "7, DUE_SOON", "8, NOT_DUE"})
    void maintenanceBoundariesPreferLastMaintenanceOverInstallation(int offset, String state) {
        Device device = device("CAM-01");
        device.setInstallationDate(TODAY.minusDays(100));
        device.setLastMaintenanceDate(TODAY.minusDays(30).plusDays(offset));
        device.setMaintenanceCycleDays(30);
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));

        var response = service.getDeviceById(device.getId()).getData();

        assertEquals(TODAY.plusDays(offset), response.getNextMaintenanceDate());
        assertEquals((long) offset, response.getDaysUntilMaintenance());
        assertEquals(state, response.getMaintenanceState());
    }

    @Test
    void firstMaintenanceUsesInstallationDateAndMissingInputsStayUnknown() {
        Device device = device("CAM-01");
        device.setInstallationDate(LocalDate.of(2026, 1, 31));
        device.setMaintenanceCycleDays(30);
        when(deviceRepository.findById(device.getId())).thenReturn(Optional.of(device));
        assertEquals(LocalDate.of(2026, 3, 2), service.getDeviceById(device.getId()).getData().getNextMaintenanceDate());

        device.setInstallationDate(null);
        assertEquals("UNKNOWN", service.getDeviceById(device.getId()).getData().getMaintenanceState());
        assertNull(service.getDeviceById(device.getId()).getData().getDaysUntilMaintenance());
        device.setInstallationDate(TODAY);
        device.setMaintenanceCycleDays(null);
        assertNull(service.getDeviceById(device.getId()).getData().getNextMaintenanceDate());
        device.setMaintenanceCycleDays(0);
        assertEquals("UNKNOWN", service.getDeviceById(device.getId()).getData().getMaintenanceState());
    }

    @Test
    void alertsIncludeOverdueAndExactCutoffSortByDateAndExcludeLaterMaintenance() {
        Device old = device("OLD");
        old.setWarrantyExpiry(TODAY.minusDays(10));
        Device boundary = device("BOUNDARY");
        boundary.setWarrantyExpiry(TODAY.plusDays(30));
        when(deviceRepository.findByWarrantyExpiryLessThanEqualAndStatusNot(
                TODAY.plusDays(30), DeviceStatus.INACTIVE)).thenReturn(List.of(boundary, old));
        Device overdue = dueDevice("OVERDUE", -3);
        overdue.setStatus(DeviceStatus.BROKEN);
        Device due = dueDevice("DUE", 0);
        Device soon = dueDevice("SOON", 7);
        Device later = dueDevice("LATER", 8);
        when(deviceRepository.findMaintenanceAlertCandidates(List.of(
                DeviceStatus.INACTIVE, DeviceStatus.UNDER_MAINTENANCE)))
                .thenReturn(List.of(later, soon, due, overdue));

        var response = service.getDeviceAlerts(null, null).getData();

        assertEquals(TODAY, response.getAsOfDate());
        assertEquals(30, response.getWarrantyDays());
        assertEquals(7, response.getMaintenanceDays());
        assertEquals(List.of("OLD", "BOUNDARY"), response.getWarrantyAlerts().stream()
                .map(device -> device.getDeviceCode()).toList());
        assertEquals(List.of("OVERDUE", "DUE", "SOON"), response.getMaintenanceAlerts().stream()
                .map(device -> device.getDeviceCode()).toList());
        assertEquals("EXPIRED", response.getWarrantyAlerts().getFirst().getWarrantyState());
        assertEquals("OVERDUE", response.getMaintenanceAlerts().getFirst().getMaintenanceState());
        assertEquals(DeviceStatus.BROKEN, response.getMaintenanceAlerts().getFirst().getStatus());
    }

    @Test
    void zeroDayWindowIncludesTodayButNotTomorrowAndAllowsDeviceInBothLists() {
        Device today = dueDevice("TODAY", 0);
        today.setWarrantyExpiry(TODAY);
        when(deviceRepository.findByWarrantyExpiryLessThanEqualAndStatusNot(TODAY, DeviceStatus.INACTIVE))
                .thenReturn(List.of(today));
        when(deviceRepository.findMaintenanceAlertCandidates(anyCollection()))
                .thenReturn(List.of(today, dueDevice("TOMORROW", 1)));

        var response = service.getDeviceAlerts(0, 0).getData();

        assertEquals(1, response.getWarrantyAlerts().size());
        assertEquals(1, response.getMaintenanceAlerts().size());
        assertEquals("TODAY", response.getMaintenanceAlerts().getFirst().getDeviceCode());
        assertEquals("EXPIRING_SOON", response.getWarrantyAlerts().getFirst().getWarrantyState());
    }

    @Test
    void emptyAlertsAreEmptyListsAndMaximumWindowIsAccepted() {
        var response = service.getDeviceAlerts(365, 365).getData();
        assertTrue(response.getWarrantyAlerts().isEmpty());
        assertTrue(response.getMaintenanceAlerts().isEmpty());
        verify(deviceRepository).findByWarrantyExpiryLessThanEqualAndStatusNot(
                TODAY.plusDays(365), DeviceStatus.INACTIVE);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 366})
    void invalidAlertWindowsAreRejectedBeforeQuerying(int window) {
        assertThrows(UserMessageException.class, () -> service.getDeviceAlerts(window, 7));
        assertThrows(UserMessageException.class, () -> service.getDeviceAlerts(30, window));
        verifyNoInteractions(deviceRepository, maintenanceRepository);
    }

    private static DeviceCreateRequest createRequest() {
        return DeviceCreateRequest.builder().deviceCode("TM-A-01").deviceName("Thang máy 1")
                .installationDate(LocalDate.of(2026, 1, 1)).maintenanceCycleDays(30).build();
    }

    private Device device(String code) {
        Device device = new Device();
        device.setId(UUID.randomUUID());
        device.setDeviceCode(code);
        device.setDeviceName("Thiết bị " + code);
        return device;
    }

    private Device dueDevice(String code, int daysUntilMaintenance) {
        Device device = device(code);
        device.setMaintenanceCycleDays(30);
        device.setLastMaintenanceDate(TODAY.minusDays(30).plusDays(daysUntilMaintenance));
        return device;
    }
}
