package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.EventMapper;
import com.hungthinh.hungthinh.models.dtos.event.EventCreateRequest;
import com.hungthinh.hungthinh.models.dtos.event.EventUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Event;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.EventRepository;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 24, 8, 0);
    @Mock private EventRepository events;
    @Mock private UserRepository users;
    private EventService service;
    private User manager;

    @BeforeEach
    void setUp() {
        service = new EventService(events, users, Mappers.getMapper(EventMapper.class));
        manager = user("manager", UserRole.MANAGER);
        authenticate(manager);
    }

    @AfterEach
    void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test
    void createNormalizesFieldsDefaultsPublicAndSetsCreatorFromAuthentication() {
        UUID id = UUID.randomUUID();
        when(events.saveAndFlush(any())).thenAnswer(invocation -> {
            Event event = invocation.getArgument(0);
            event.setId(id);
            return event;
        });
        var request = request();
        request.setDescription(" Nội dung ");
        request.setLocation(" Hội trường ");
        request.setEventType(" Họp cư dân ");
        var result = service.createEvent(request);

        assertTrue(result.isStatus());
        assertEquals(id, result.getData());
        ArgumentCaptor<Event> saved = ArgumentCaptor.forClass(Event.class);
        verify(events).saveAndFlush(saved.capture());
        assertSame(manager, saved.getValue().getCreatedBy());
        assertEquals("Họp cư dân", saved.getValue().getTitle());
        assertEquals("Nội dung", saved.getValue().getDescription());
        assertEquals("Hội trường", saved.getValue().getLocation());
        assertEquals("Họp cư dân", saved.getValue().getEventType());
        assertEquals(Boolean.TRUE, saved.getValue().getIsPublic());
        assertTrue(Event.builder().build().getIsPublic());
    }

    @Test
    void privateHistoricalAndPointEventsAreSupported() {
        var request = request();
        request.setIsPublic(false);
        request.setStartTime(START.minusYears(5));
        request.setEndTime(START.minusYears(5));
        request.setLocation(" ");
        request.setEventType(" ");
        request.setDescription(" ");
        service.createEvent(request);
        verify(events).saveAndFlush(argThat(event -> Boolean.FALSE.equals(event.getIsPublic())
                && event.getStartTime().equals(event.getEndTime()) && event.getLocation() == null
                && event.getDescription() == null && event.getEventType() == null));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void createRejectsInvalidInputsEvenOutsideController(EventCreateRequest request) {
        assertThrows(UserMessageException.class, () -> service.createEvent(request));
        verifyNoInteractions(events);
    }

    static Stream<EventCreateRequest> invalidRequests() {
        var noTitle = request();
        noTitle.setTitle(" ");
        var longTitle = request();
        longTitle.setTitle("a".repeat(201));
        var noStart = request();
        noStart.setStartTime(null);
        var invalidEnd = request();
        invalidEnd.setEndTime(START.minusSeconds(1));
        var longDescription = request();
        longDescription.setDescription("a".repeat(10001));
        var longLocation = request();
        longLocation.setLocation("a".repeat(201));
        var longType = request();
        longType.setEventType("a".repeat(51));
        return Stream.of(null, noTitle, longTitle, noStart, invalidEnd, longDescription, longLocation, longType);
    }

    @Test
    void putReplacesEditableFieldsClearsOptionalsAndPreservesIdentityCreatorAndAudit() {
        Event event = event(false);
        event.setDescription("old");
        event.setLocation("old");
        event.setEventType("old");
        event.setEndTime(START.plusHours(1));
        var created = event.getCreateTime();
        var modified = event.getLastModifiedTime();
        when(events.findByIdForUpdate(event.getId())).thenReturn(Optional.of(event));
        var request = EventUpdateRequest.builder().title(" Lịch mới ").startTime(START.plusDays(1)).isPublic(true).build();

        assertTrue(service.updateEvent(event.getId(), request).isStatus());

        assertEquals("Lịch mới", event.getTitle());
        assertEquals(START.plusDays(1), event.getStartTime());
        assertTrue(event.getIsPublic());
        assertNull(event.getEndTime());
        assertNull(event.getDescription());
        assertNull(event.getLocation());
        assertNull(event.getEventType());
        assertSame(manager, event.getCreatedBy());
        assertEquals(created, event.getCreateTime());
        assertEquals(modified, event.getLastModifiedTime());
        verify(events).saveAndFlush(event);
    }

    @Test
    void putRequiresExplicitVisibilityAndValidTimeRange() {
        Event event = event(false);
        when(events.findByIdForUpdate(event.getId())).thenReturn(Optional.of(event));
        var request = EventUpdateRequest.builder().title("Lịch mới").startTime(START).build();
        assertThrows(UserMessageException.class, () -> service.updateEvent(event.getId(), request));
        request.setIsPublic(false);
        request.setEndTime(START.minusMinutes(1));
        assertThrows(UserMessageException.class, () -> service.updateEvent(event.getId(), request));
        verify(events, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MANAGER"})
    void managementCanFilterAllPublicOrPrivateEvents(UserRole role) {
        authenticate(user("management", role));
        service.getEvents(START, START.plusHours(1), null, " Họp cư dân ");
        service.getEvents(null, null, false, null);
        service.getEvents(null, null, true, " ");
        verify(events).search(START, START.plusHours(1), null, "Họp cư dân");
        verify(events).search(null, null, false, null);
        verify(events).search(null, null, true, null);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"RESIDENT", "TECHNICIAN", "ACCOUNTANT"})
    void nonManagementAlwaysGetsPublicOnlyAndCannotRequestPrivateEvents(UserRole role) {
        authenticate(user("reader", role));
        assertTrue(service.getEvents(null, null, null, null).getData().isEmpty());
        verify(events).search(null, null, true, null);
        assertThrows(AccessDeniedException.class, () -> service.getEvents(null, null, false, null));
        verify(events, never()).search(any(), any(), eq(false), any());
    }

    @Test
    void filterSupportsOpenBoundsAndInstantWindowButRejectsReversedRange() {
        service.getEvents(START, null, null, null);
        service.getEvents(null, START, null, null);
        service.getEvents(START, START, null, null);
        verify(events).search(START, null, null, null);
        verify(events).search(null, START, null, null);
        verify(events).search(START, START, null, null);
        assertThrows(UserMessageException.class, () -> service.getEvents(START.plusNanos(1), START, null, null));
        assertThrows(UserMessageException.class, () -> service.getEvents(null, null, null, "a".repeat(51)));
    }

    @Test
    void getMapsCreatorMetadataAndProtectsPrivateAndLegacyNullVisibility() {
        Event event = event(true);
        when(events.findWithDetailsById(event.getId())).thenReturn(Optional.of(event));
        authenticate(user("resident", UserRole.RESIDENT));
        var response = service.getEvent(event.getId()).getData();
        assertEquals(manager.getId(), response.getCreatedById());
        assertEquals("manager", response.getCreatedByUsername());
        assertTrue(response.getIsPublic());
        event.setIsPublic(false);
        assertThrows(AccessDeniedException.class, () -> service.getEvent(event.getId()));
        event.setIsPublic(null);
        assertThrows(AccessDeniedException.class, () -> service.getEvent(event.getId()));
        authenticate(manager);
        assertTrue(service.getEvent(event.getId()).isStatus());
    }

    @Test
    void deleteLocksRecordBeforeDeletionAndFlush() {
        Event event = event(false);
        when(events.findByIdForUpdate(event.getId())).thenReturn(Optional.of(event));
        assertTrue(service.deleteEvent(event.getId()).isStatus());
        var order = inOrder(events);
        order.verify(events).findByIdForUpdate(event.getId());
        order.verify(events).delete(event);
        order.verify(events).flush();
    }

    @Test
    void missingIdsAndMissingRecordsReturnUserErrors() {
        UUID id = UUID.randomUUID();
        assertThrows(UserMessageException.class, () -> service.getEvent(null));
        assertThrows(UserMessageException.class, () -> service.getEvent(id));
        assertThrows(UserMessageException.class, () -> service.updateEvent(id, null));
        assertThrows(UserMessageException.class, () -> service.updateEvent(id,
                EventUpdateRequest.builder().title("Lịch").startTime(START).isPublic(false).build()));
        assertThrows(UserMessageException.class, () -> service.deleteEvent(null));
        assertThrows(UserMessageException.class, () -> service.deleteEvent(id));
        verify(events, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"RESIDENT", "TECHNICIAN", "ACCOUNTANT"})
    void nonManagementCannotCreateUpdateOrDelete(UserRole role) {
        authenticate(user("other", role));
        assertThrows(AccessDeniedException.class, () -> service.createEvent(request()));
        assertThrows(AccessDeniedException.class, () -> service.updateEvent(UUID.randomUUID(),
                EventUpdateRequest.builder().title("Lịch").startTime(START).isPublic(true).build()));
        assertThrows(AccessDeniedException.class, () -> service.deleteEvent(UUID.randomUUID()));
        verifyNoInteractions(events);
    }

    @Test
    void anonymousAndMissingAccountsAreRejected() {
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.getEvents(null, null, null, null));
        assertThrows(AccessDeniedException.class, () -> service.createEvent(request()));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "missing", "", List.of(new SimpleGrantedAuthority("ROLE_MANAGER"))));
        assertThrows(AccessDeniedException.class, () -> service.getEvent(UUID.randomUUID()));
        verifyNoInteractions(events);
    }

    private static EventCreateRequest request() {
        return EventCreateRequest.builder().title(" Họp cư dân ").startTime(START).build();
    }

    private Event event(boolean isPublic) {
        Event event = Event.builder().title("Họp cư dân").startTime(START).createdBy(manager).isPublic(isPublic).build();
        event.setId(UUID.randomUUID());
        return event;
    }

    private User user(String username, UserRole role) {
        User user = User.builder().username(username).role(role).build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), "", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        lenient().when(users.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
    }
}
