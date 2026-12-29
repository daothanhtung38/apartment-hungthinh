package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.NotificationMapper;
import com.hungthinh.hungthinh.models.dtos.notification.NotificationCreateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Notification;
import com.hungthinh.hungthinh.models.entities.bases.NotificationRecipient;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.Priority;
import com.hungthinh.hungthinh.models.entities.enums.TargetType;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.NotificationRecipientRepository;
import com.hungthinh.hungthinh.repositories.NotificationRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    @Mock private NotificationRepository notifications;
    @Mock private NotificationRecipientRepository recipients;
    @Mock private ApartmentRepository apartments;
    @Mock private UserRepository users;

    private NotificationService service;
    private User manager;
    private User resident;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, recipients, apartments, users,
                Mappers.getMapper(NotificationMapper.class), CLOCK);
        manager = user("manager", UserRole.MANAGER);
        resident = user("resident", UserRole.RESIDENT);
        authenticate(manager);
    }

    @AfterEach
    void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test
    void sendUsesServerIdentityAndTimeDefaultsPriorityAndDeduplicatesRecipients() {
        Apartment apartment = apartment("A101", "A", 1);
        when(apartments.findById(apartment.getId())).thenReturn(Optional.of(apartment));
        User tenant = user("tenant", UserRole.RESIDENT);
        when(users.findResidentsInApartments(List.of(apartment.getId()), UserRole.RESIDENT))
                .thenReturn(List.of(resident, resident, tenant, manager));
        UUID id = UUID.randomUUID();
        when(notifications.saveAndFlush(any())).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            notification.setId(id);
            return notification;
        });
        var request = request(TargetType.APARTMENT, " " + apartment.getId() + " ");
        var result = service.sendNotification(request);

        assertTrue(result.isStatus());
        assertEquals(id, result.getData().id());
        assertEquals(2, result.getData().recipientCount());
        assertEquals(LocalDateTime.of(2026, 12, 24, 11, 0), result.getData().sendTime());
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).saveAndFlush(saved.capture());
        assertSame(manager, saved.getValue().getSender());
        assertEquals("Thông báo", saved.getValue().getTitle());
        assertEquals("Nội dung", saved.getValue().getContent());
        assertEquals(Priority.NORMAL, saved.getValue().getPriority());
        assertEquals(apartment.getId().toString(), saved.getValue().getTargetValue());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<NotificationRecipient>> deliveries = ArgumentCaptor.forClass(List.class);
        verify(recipients).saveAll(deliveries.capture());
        assertEquals(List.of(resident.getId(), tenant.getId()), deliveries.getValue().stream()
                .map(delivery -> delivery.getResident().getId()).toList());
        assertTrue(deliveries.getValue().stream().allMatch(delivery -> delivery.getNotification() == saved.getValue()));
        verify(recipients).flush();
    }

    @ParameterizedTest
    @EnumSource(TargetType.class)
    void resolvesEveryTargetTypeBeforeSelectingUsers(TargetType type) {
        Apartment apartment = apartment("A101", "A", 1);
        String value = switch (type) {
            case ALL -> null;
            case BLOCK -> " A ";
            case FLOOR -> "01";
            case APARTMENT -> apartment.getId().toString();
        };
        switch (type) {
            case ALL -> when(apartments.findAll()).thenReturn(List.of(apartment));
            case BLOCK -> when(apartments.findByBlockIgnoreCase("A")).thenReturn(List.of(apartment));
            case FLOOR -> when(apartments.findByFloor(1)).thenReturn(List.of(apartment));
            case APARTMENT -> when(apartments.findById(apartment.getId())).thenReturn(Optional.of(apartment));
        }
        when(users.findResidentsInApartments(List.of(apartment.getId()), UserRole.RESIDENT)).thenReturn(List.of(resident));

        assertEquals(1, service.sendNotification(request(type, value)).getData().recipientCount());

        verify(notifications).saveAndFlush(argThat(notification -> notification.getTargetType() == type
                && (type != TargetType.FLOOR || "1".equals(notification.getTargetValue()))));
    }

    @Test
    void floorCanBeRestrictedToOneBlockAndGroundAndBasementAreSupported() {
        Apartment apartment = apartment("A001", "A", 0);
        when(apartments.findByFloorAndBlockIgnoreCase(0, "A")).thenReturn(List.of(apartment));
        when(users.findResidentsInApartments(List.of(apartment.getId()), UserRole.RESIDENT)).thenReturn(List.of(resident));
        var request = request(TargetType.FLOOR, " 00 ");
        request.setTargetBlock(" A ");
        service.sendNotification(request);
        verify(notifications).saveAndFlush(argThat(notification -> "0".equals(notification.getTargetValue())
                && "A".equals(notification.getTargetBlock())));
        request.setTargetBlock(null);
        request.setTargetValue("-1");
        when(apartments.findByFloor(-1)).thenReturn(List.of(apartment));
        service.sendNotification(request);
        verify(apartments, never()).findByFloor(0);
    }

    @ParameterizedTest
    @EnumSource(Priority.class)
    void explicitPriorityIsPreserved(Priority priority) {
        Apartment apartment = apartment("A101", "A", 1);
        when(apartments.findAll()).thenReturn(List.of(apartment));
        when(users.findResidentsInApartments(List.of(apartment.getId()), UserRole.RESIDENT)).thenReturn(List.of(resident));
        var request = request(TargetType.ALL, null);
        request.setPriority(priority);
        service.sendNotification(request);
        verify(notifications).saveAndFlush(argThat(notification -> notification.getPriority() == priority));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidRequestsDoNotPersistAnything(NotificationCreateRequest request) {
        assertThrows(UserMessageException.class, () -> service.sendNotification(request));
        verify(notifications, never()).saveAndFlush(any());
        verifyNoInteractions(recipients);
    }

    static Stream<NotificationCreateRequest> invalidRequests() {
        var missingType = request(null, null);
        var blankTitle = request(TargetType.ALL, null);
        blankTitle.setTitle(" ");
        var longTitle = request(TargetType.ALL, null);
        longTitle.setTitle("a".repeat(201));
        var longContent = request(TargetType.ALL, null);
        longContent.setContent("a".repeat(10001));
        var invalidBlockScope = request(TargetType.ALL, null);
        invalidBlockScope.setTargetBlock("A");
        return Stream.of(null, missingType, blankTitle, longTitle, longContent, invalidBlockScope,
                request(TargetType.ALL, "A"), request(TargetType.BLOCK, null), request(TargetType.BLOCK, "A".repeat(11)),
                request(TargetType.FLOOR, null), request(TargetType.FLOOR, "first"), request(TargetType.FLOOR, "2147483648"),
                request(TargetType.APARTMENT, "A101"), request(TargetType.APARTMENT, null));
    }

    @Test
    void missingTargetsAndNoEligibleRecipientsAreRejected() {
        assertThrows(UserMessageException.class, () -> service.sendNotification(request(TargetType.ALL, null)));
        assertThrows(UserMessageException.class, () -> service.sendNotification(request(TargetType.BLOCK, "Z")));
        assertThrows(UserMessageException.class, () -> service.sendNotification(request(TargetType.APARTMENT, UUID.randomUUID().toString())));
        Apartment apartment = apartment("A101", "A", 1);
        when(apartments.findAll()).thenReturn(List.of(apartment));
        assertThrows(UserMessageException.class, () -> service.sendNotification(request(TargetType.ALL, null)));
        verify(notifications, never()).saveAndFlush(any());
        verifyNoInteractions(recipients);
    }

    @Test
    void recipientPersistenceFailureIsNotReportedAsSuccess() {
        Apartment apartment = apartment("A101", "A", 1);
        when(apartments.findAll()).thenReturn(List.of(apartment));
        when(users.findResidentsInApartments(List.of(apartment.getId()), UserRole.RESIDENT)).thenReturn(List.of(resident));
        when(recipients.saveAll(anyList())).thenThrow(new DataIntegrityViolationException("delivery failed"));
        assertThrows(DataIntegrityViolationException.class, () -> service.sendNotification(request(TargetType.ALL, null)));
        verify(recipients, never()).flush();
    }

    @Test
    void residentDetailRequiresDeliveryBeforeLoadingContent() {
        authenticate(resident);
        UUID id = UUID.randomUUID();
        assertThrows(AccessDeniedException.class, () -> service.getNotification(id));
        verify(notifications, never()).findWithDetailsById(any());
        when(recipients.existsByNotificationIdAndResidentId(id, resident.getId())).thenReturn(true);
        Notification notification = notification();
        when(notifications.findWithDetailsById(id)).thenReturn(Optional.of(notification));
        var response = service.getNotification(id).getData();
        assertEquals("manager", response.getSenderUsername());
        assertEquals("Toàn bộ", response.getTargetTypeDisplay());
        assertEquals(Priority.NORMAL, response.getPriority());
        assertEquals("Bình thường", response.getPriorityDisplay());
        verifyNoInteractions(apartments);
    }

    @Test
    void managementCanReadAnyNotificationAndMissingIdsAreValidated() {
        UUID id = UUID.randomUUID();
        assertThrows(UserMessageException.class, () -> service.getNotification(null));
        assertThrows(UserMessageException.class, () -> service.getNotification(id));
        when(notifications.findWithDetailsById(id)).thenReturn(Optional.of(notification()));
        assertTrue(service.getNotification(id).isStatus());
        verifyNoInteractions(recipients);
    }

    @Test
    void inboxIsBoundToActorAndDoesNotRecalculateCurrentResidence() {
        authenticate(resident);
        LocalDate date = LocalDate.of(2026, 12, 24);
        service.getMyNotifications(Priority.HIGH, date, date);
        verify(notifications).findDeliveredTo(resident.getId(), Priority.HIGH,
                date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        verifyNoInteractions(apartments, recipients);
    }

    @Test
    void managementFiltersAndDateValidationUseSendDate() {
        LocalDate date = LocalDate.of(2026, 12, 24);
        service.getNotifications(TargetType.BLOCK, Priority.URGENT, date, date);
        verify(notifications).search(TargetType.BLOCK, Priority.URGENT, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        assertThrows(UserMessageException.class, () -> service.getNotifications(null, null, date.plusDays(1), date));
        assertThrows(UserMessageException.class, () -> service.getNotifications(null, null, null, LocalDate.MAX));
        authenticate(resident);
        assertThrows(UserMessageException.class, () -> service.getMyNotifications(null, date.plusDays(1), date));
    }

    @Test
    void targetsContainOnlyApartmentScopeMetadataInStableOrder() {
        Apartment a = apartment("A201", "A", 2);
        Apartment b = apartment("A101", "A", 1);
        Apartment c = apartment("001", null, 0);
        when(apartments.findAll()).thenReturn(List.of(c, a, b));
        assertEquals(List.of("A101", "A201", "001"), service.getTargets().getData().stream()
                .map(target -> target.apartmentNumber()).toList());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"RESIDENT", "TECHNICIAN", "ACCOUNTANT"})
    void nonManagementCannotSendBrowseAllOrChooseTargets(UserRole role) {
        authenticate(user("other", role));
        assertThrows(AccessDeniedException.class, () -> service.sendNotification(request(TargetType.ALL, null)));
        assertThrows(AccessDeniedException.class, () -> service.getNotifications(null, null, null, null));
        assertThrows(AccessDeniedException.class, service::getTargets);
        verifyNoInteractions(notifications, apartments, recipients);
    }

    @Test
    void managementCannotImpersonateResidentInboxAndAnonymousCannotRead() {
        assertThrows(AccessDeniedException.class, () -> service.getMyNotifications(null, null, null));
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.getNotification(UUID.randomUUID()));
        assertThrows(AccessDeniedException.class, () -> service.getMyNotifications(null, null, null));
    }

    @Test void adminEditsContentWithoutChangingOriginalSenderTimeOrRecipientSnapshot() {
        authenticate(user("admin", UserRole.ADMIN));
        Notification saved = notification(); saved.setId(UUID.randomUUID());
        LocalDateTime originalTime = saved.getSendTime();
        User originalSender = saved.getSender();
        when(notifications.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        var update = request(TargetType.ALL, null); update.setTitle(" New title "); update.setPriority(Priority.HIGH);
        var result = service.updateNotification(saved.getId(), update);
        assertEquals("New title", result.getData().getTitle());
        assertEquals(Priority.HIGH, result.getData().getPriority());
        assertSame(originalSender, saved.getSender()); assertEquals(originalTime, saved.getSendTime());
        verifyNoInteractions(apartments, recipients);
    }

    @Test void adminChangingScopeReplacesRecipientsWithDistinctNewAudience() {
        authenticate(user("admin", UserRole.ADMIN));
        Notification saved = notification(); saved.setId(UUID.randomUUID());
        Apartment home = apartment("B101", "B", 1);
        User next = user("next", UserRole.RESIDENT);
        when(notifications.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        when(apartments.findByBlockIgnoreCase("B")).thenReturn(List.of(home));
        when(users.findResidentsInApartments(List.of(home.getId()), UserRole.RESIDENT)).thenReturn(List.of(next, next));
        service.updateNotification(saved.getId(), request(TargetType.BLOCK, "B"));
        assertEquals(TargetType.BLOCK, saved.getTargetType()); assertEquals("B", saved.getTargetValue());
        verify(recipients).deleteByNotificationId(saved.getId());
        verify(recipients).saveAll(argThat(rows -> java.util.stream.StreamSupport.stream(rows.spliterator(), false)
                .map(row -> row.getResident().getId()).toList().equals(List.of(next.getId()))));
        verify(recipients).flush();
    }

    @Test void invalidNewAudienceDoesNotRemoveExistingDeliveriesOrEditContent() {
        authenticate(user("admin", UserRole.ADMIN));
        Notification saved = notification(); saved.setId(UUID.randomUUID());
        when(notifications.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        assertThrows(UserMessageException.class, () -> service.updateNotification(saved.getId(), request(TargetType.BLOCK, "MISSING")));
        assertEquals("Thông báo", saved.getTitle());
        verify(notifications, never()).saveAndFlush(any(Notification.class));
        verifyNoInteractions(recipients);
    }

    @Test void adminDeletesDeliveriesBeforeDeletingNotification() {
        authenticate(user("admin", UserRole.ADMIN));
        Notification saved = notification(); saved.setId(UUID.randomUUID());
        when(notifications.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        assertTrue(service.deleteNotification(saved.getId()).isStatus());
        var order = inOrder(recipients, notifications);
        order.verify(recipients).deleteByNotificationId(saved.getId());
        order.verify(notifications).delete(saved);
        order.verify(notifications).flush();
    }

    @ParameterizedTest @EnumSource(value = UserRole.class, names = {"MANAGER", "RESIDENT", "TECHNICIAN", "ACCOUNTANT"})
    void onlyAdminCanUpdateOrDeleteNotifications(UserRole role) {
        authenticate(user("other", role));
        assertThrows(AccessDeniedException.class, () -> service.updateNotification(UUID.randomUUID(), request(TargetType.ALL, null)));
        assertThrows(AccessDeniedException.class, () -> service.deleteNotification(UUID.randomUUID()));
        verifyNoInteractions(notifications, apartments, recipients);
    }

    @Test void missingNotificationsCannotBeUpdatedOrDeleted() {
        authenticate(user("admin", UserRole.ADMIN));
        assertThrows(UserMessageException.class, () -> service.updateNotification(UUID.randomUUID(), request(TargetType.ALL, null)));
        assertThrows(UserMessageException.class, () -> service.deleteNotification(UUID.randomUUID()));
        verifyNoInteractions(recipients);
    }

    private static NotificationCreateRequest request(TargetType type, String value) {
        return NotificationCreateRequest.builder().title(" Thông báo ").content(" Nội dung ")
                .targetType(type).targetValue(value).build();
    }

    private Notification notification() {
        return Notification.builder().title("Thông báo").content("Nội dung").sender(manager)
                .targetType(TargetType.ALL).priority(null).build();
    }

    private Apartment apartment(String number, String block, int floor) {
        Apartment apartment = Apartment.builder().apartmentNumber(number).block(block).floor(floor).build();
        apartment.setId(UUID.randomUUID());
        return apartment;
    }

    private User user(String name, UserRole role) {
        User user = User.builder().username(name).role(role).build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), "", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        lenient().when(users.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
    }
}
