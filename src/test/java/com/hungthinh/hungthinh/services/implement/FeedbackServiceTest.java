package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.FeedbackMapper;
import com.hungthinh.hungthinh.mapper.ResidentMapper;
import com.hungthinh.hungthinh.models.dtos.feedback.*;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentUpdateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Feedback;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackCategory;
import com.hungthinh.hungthinh.models.entities.enums.FeedbackStatus;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.FeedbackRepository;
import com.hungthinh.hungthinh.repositories.ResidentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedbackServiceTest {
    @Mock
    private FeedbackRepository feedbacks;
    @Mock
    private ApartmentRepository apartments;
    @Mock
    private ResidentRepository residents;
    @Mock
    private UserRepository users;

    private FeedbackService service;
    private User resident;
    private User manager;
    private User technician;

    @BeforeEach
    void setUp() {
        service = new FeedbackService(feedbacks, apartments, residents, users, Mappers.getMapper(FeedbackMapper.class));
        resident = user("resident", UserRole.RESIDENT);
        manager = user("manager", UserRole.MANAGER);
        technician = user("tech", UserRole.TECHNICIAN);
        authenticate(resident);
    }

    @AfterEach
    void cleanSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownerCreatesNormalizedFeedbackUsingAuthenticatedAccount() {
        Apartment apartment = apartment();
        when(apartments.findByApartmentNumber("A101")).thenReturn(Optional.of(apartment));
        UUID id = UUID.randomUUID();
        when(feedbacks.saveAndFlush(any())).thenAnswer(invocation -> {
            Feedback saved = invocation.getArgument(0);
            saved.setId(id);
            return saved;
        });

        var result = service.createFeedback(request());

        assertEquals(id, result.getData());
        verify(feedbacks).saveAndFlush(argThat(feedback ->
                feedback.getResident() == resident && feedback.getApartment() == apartment
                        && feedback.getStatus() == FeedbackStatus.PENDING && feedback.getAssignedTo() == null
                        && feedback.getResponse() == null && "MAINTENANCE".equals(feedback.getCategory())
                        && "Rò nước".equals(feedback.getTitle()) && "Kiểm tra đường ống".equals(feedback.getContent())));
        verifyNoInteractions(residents);
    }

    @Test
    void linkedTenantCanCreateButUnrelatedAccountCannotChooseApartment() {
        Apartment apartment = apartment();
        apartment.setOwner(manager);
        when(apartments.findByApartmentNumber("A101")).thenReturn(Optional.of(apartment));
        when(residents.existsByUserIdAndApartmentId(resident.getId(), apartment.getId())).thenReturn(true, false);

        assertTrue(service.createFeedback(request()).isStatus());
        assertThrows(AccessDeniedException.class, () -> service.createFeedback(request()));
        verify(feedbacks, times(1)).saveAndFlush(any());
    }

    @Test
    void invalidRequestsAndMissingApartmentDoNotSave() {
        assertThrows(UserMessageException.class, () -> service.createFeedback(null));
        assertThrows(UserMessageException.class, () -> service.createFeedback(FeedbackCreateRequest.builder().build()));
        FeedbackCreateRequest request = request();
        request.setTitle(" ");
        assertThrows(UserMessageException.class, () -> service.createFeedback(request));
        request.setTitle("a".repeat(201));
        assertThrows(UserMessageException.class, () -> service.createFeedback(request));
        assertThrows(UserMessageException.class, () -> service.createFeedback(request()));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MANAGER", "TECHNICIAN", "ACCOUNTANT"})
    void staffCannotSubmitAsResident(UserRole role) {
        authenticate(user("staff", role));
        assertThrows(AccessDeniedException.class, () -> service.createFeedback(request()));
        verifyNoInteractions(feedbacks, apartments, residents);
    }

    @Test
    void residentListForcesOwnAuthorAndCannotFilterAnotherResident() {
        assertTrue(service.getFeedbacks(null, null, null, null, null, null, null).getData().isEmpty());
        verify(feedbacks).search(null, null, null, resident.getId(), null, null, null);
        assertThrows(AccessDeniedException.class, () -> service.getFeedbacks(null, null, null,
                UUID.randomUUID(), null, null, null));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"TECHNICIAN", "ACCOUNTANT"})
    void staffListForcesOwnAssignment(UserRole role) {
        User staff = user("staff", role);
        authenticate(staff);
        service.getFeedbacks(null, null, null, null, null, null, null);
        verify(feedbacks).search(null, null, null, null, staff.getId(), null, null);
        assertThrows(AccessDeniedException.class, () -> service.getFeedbacks(null, null, null, null,
                UUID.randomUUID(), null, null));
    }

    @Test
    void managerCombinesFiltersAndIncludesEntireEndDate() {
        authenticate(manager);
        LocalDate date = LocalDate.of(2026, 12, 23);
        service.getFeedbacks(" A101 ", FeedbackCategory.MAINTENANCE, FeedbackStatus.PENDING,
                resident.getId(), technician.getId(), date, date);
        verify(feedbacks).search("A101", "MAINTENANCE", FeedbackStatus.PENDING, resident.getId(), technician.getId(),
                date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        assertThrows(UserMessageException.class, () -> service.getFeedbacks(null, null, null, null, null, date.plusDays(1), date));
        assertThrows(UserMessageException.class, () -> service.getFeedbacks(null, null, null, null, null, null, LocalDate.MAX));
    }

    @Test
    void residentsCannotReadOthersFeedbackEvenInSameApartmentAndStaffNeedAssignment() {
        Feedback feedback = feedback(FeedbackStatus.PENDING);
        when(feedbacks.findWithDetailsById(feedback.getId())).thenReturn(Optional.of(feedback));
        assertEquals("Bảo trì", service.getFeedback(feedback.getId()).getData().getCategoryDisplay());
        authenticate(user("other-resident", UserRole.RESIDENT));
        assertThrows(AccessDeniedException.class, () -> service.getFeedback(feedback.getId()));
        authenticate(technician);
        assertThrows(AccessDeniedException.class, () -> service.getFeedback(feedback.getId()));
        feedback.setAssignedTo(technician);
        assertEquals(resident.getUsername(), service.getFeedback(feedback.getId()).getData().getResidentUsername());
        authenticate(manager);
        feedback.setAssignedTo(null);
        assertTrue(service.getFeedback(feedback.getId()).isStatus());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "MANAGER", "TECHNICIAN", "ACCOUNTANT"})
    void managementCanAssignAnyStaffRole(UserRole role) {
        authenticate(manager);
        Feedback feedback = lockedFeedback(FeedbackStatus.PENDING);
        User staff = user("handler", role);
        when(users.findById(staff.getId())).thenReturn(Optional.of(staff));
        assertTrue(service.assignFeedback(feedback.getId(),
                FeedbackAssignRequest.builder().assignedToId(staff.getId()).build()).isStatus());
        assertSame(staff, feedback.getAssignedTo());
        assertEquals(FeedbackStatus.PENDING, feedback.getStatus());
    }

    @Test
    void assignmentRejectsResidentAndMissingOrClosedTargets() {
        authenticate(manager);
        Feedback feedback = lockedFeedback(FeedbackStatus.PENDING);
        when(users.findById(resident.getId())).thenReturn(Optional.of(resident));
        assertThrows(UserMessageException.class, () -> service.assignFeedback(feedback.getId(),
                FeedbackAssignRequest.builder().assignedToId(resident.getId()).build()));
        assertThrows(UserMessageException.class, () -> service.assignFeedback(feedback.getId(),
                FeedbackAssignRequest.builder().assignedToId(UUID.randomUUID()).build()));
        feedback.setStatus(FeedbackStatus.RESOLVED);
        assertThrows(UserMessageException.class, () -> service.assignFeedback(feedback.getId(),
                FeedbackAssignRequest.builder().assignedToId(technician.getId()).build()));
        assertThrows(UserMessageException.class, () -> service.assignFeedback(feedback.getId(), null));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void assignedHandlerStartsResolvesAndResidentClosesWithoutChangingReply() {
        Feedback feedback = lockedFeedback(FeedbackStatus.PENDING);
        feedback.setAssignedTo(technician);
        authenticate(technician);
        service.updateStatus(feedback.getId(), progress(FeedbackStatus.IN_PROGRESS, null));
        assertEquals(FeedbackStatus.IN_PROGRESS, feedback.getStatus());
        assertThrows(UserMessageException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.RESOLVED, null)));
        service.updateStatus(feedback.getId(), progress(FeedbackStatus.RESOLVED, " Đã sửa xong "));
        assertEquals("Đã sửa xong", feedback.getResponse());
        authenticate(resident);
        service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, null));
        assertEquals(FeedbackStatus.CLOSED, feedback.getStatus());
        assertEquals("Đã sửa xong", feedback.getResponse());
    }

    @Test
    void residentCannotModifyResponseProgressOrCloseAnotherAuthorsFeedback() {
        Feedback feedback = lockedFeedback(FeedbackStatus.RESOLVED);
        feedback.setResponse("BQL đã trả lời");
        assertThrows(AccessDeniedException.class, () -> service.updateResponse(feedback.getId(),
                FeedbackResponseRequest.builder().response("Giả trả lời").build()));
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.IN_PROGRESS, null)));
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, "Sửa câu trả lời")));
        authenticate(user("other", UserRole.RESIDENT));
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, null)));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void handlersCannotSelfAssignAccessUnassignedWorkOrCloseResolvedFeedback() {
        Feedback feedback = lockedFeedback(FeedbackStatus.PENDING);
        authenticate(technician);
        assertThrows(AccessDeniedException.class, () -> service.assignFeedback(feedback.getId(),
                FeedbackAssignRequest.builder().assignedToId(technician.getId()).build()));
        assertThrows(AccessDeniedException.class, () -> service.updateResponse(feedback.getId(),
                FeedbackResponseRequest.builder().response("Trả lời").build()));
        feedback.setAssignedTo(technician);
        feedback.setStatus(FeedbackStatus.RESOLVED);
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, null)));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void managerCanRejectPendingWithExplanationButCannotStartWithoutAssignment() {
        authenticate(manager);
        Feedback feedback = lockedFeedback(FeedbackStatus.PENDING);
        assertThrows(UserMessageException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.IN_PROGRESS, null)));
        assertThrows(UserMessageException.class, () -> service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, null)));
        service.updateStatus(feedback.getId(), progress(FeedbackStatus.CLOSED, "Trùng phản ánh đã tiếp nhận"));
        assertEquals(FeedbackStatus.CLOSED, feedback.getStatus());
    }

    @ParameterizedTest
    @CsvSource({"PENDING,RESOLVED", "PENDING,PENDING", "IN_PROGRESS,PENDING", "IN_PROGRESS,CLOSED",
            "RESOLVED,PENDING", "RESOLVED,IN_PROGRESS", "CLOSED,IN_PROGRESS"})
    void rejectsInvalidTransitions(FeedbackStatus before, FeedbackStatus after) {
        authenticate(manager);
        Feedback feedback = lockedFeedback(before);
        assertThrows(UserMessageException.class, () -> service.updateStatus(feedback.getId(), progress(after, "Trả lời")));
        verify(feedbacks, never()).saveAndFlush(any());
    }

    @Test
    void responseCanBeUpdatedBeforeClosingAndExistingReplyCanResolveJob() {
        Feedback feedback = lockedFeedback(FeedbackStatus.IN_PROGRESS);
        feedback.setAssignedTo(technician);
        authenticate(technician);
        service.updateResponse(feedback.getId(), FeedbackResponseRequest.builder().response(" Hoàn tất kiểm tra ").build());
        service.updateStatus(feedback.getId(), progress(FeedbackStatus.RESOLVED, null));
        assertEquals("Hoàn tất kiểm tra", feedback.getResponse());
        assertThrows(UserMessageException.class, () -> service.updateResponse(feedback.getId(), FeedbackResponseRequest.builder().response(" ").build()));
        feedback.setStatus(FeedbackStatus.CLOSED);
        assertThrows(UserMessageException.class, () -> service.updateResponse(feedback.getId(), FeedbackResponseRequest.builder().response("Sửa").build()));
    }

    @Test
    void categoriesAndStaffDropdownExposeSafeMetadata() {
        assertEquals(5, service.getCategories().getData().size());
        assertThrows(AccessDeniedException.class, () -> service.getAssignees());
        authenticate(manager);
        when(users.findByRoleInOrderByUsernameAsc(anyCollection())).thenReturn(List.of(technician));
        var staff = service.getAssignees().getData().getFirst();
        assertEquals(technician.getId(), staff.id());
        assertEquals(UserRole.TECHNICIAN, staff.role());
    }

    @Test
    void legacyCategoryDisplayAndResidentAccountMappingRemainCompatible() {
        FeedbackMapper mapper = Mappers.getMapper(FeedbackMapper.class);
        assertEquals("Bảo trì", mapper.categoryDisplay("Bảo trì"));
        assertEquals("custom", mapper.categoryDisplay("custom"));
        Resident record = Resident.builder().fullName("Người thuê").apartment(apartment()).user(resident).build();
        ResidentMapper residentMapper = Mappers.getMapper(ResidentMapper.class);
        residentMapper.updateResident(ResidentUpdateRequest.builder().fullName("Tên mới").phone("0123").build(), record);
        assertSame(resident, record.getUser());
        assertEquals(resident.getId(), residentMapper.toResponse(record).getUserId());
    }

    @Test
    void missingRecordsAndUnauthenticatedCallsAreRejected() {
        assertThrows(UserMessageException.class, () -> service.getFeedback(null));
        assertThrows(UserMessageException.class, () -> service.getFeedback(UUID.randomUUID()));
        authenticate(manager);
        assertThrows(UserMessageException.class, () -> service.updateResponse(UUID.randomUUID(), null));
        assertThrows(UserMessageException.class, () -> service.updateStatus(UUID.randomUUID(), null));
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, service::getCategories);
    }

    private Feedback lockedFeedback(FeedbackStatus status) {
        Feedback feedback = feedback(status);
        when(feedbacks.findByIdForUpdate(feedback.getId())).thenReturn(Optional.of(feedback));
        return feedback;
    }

    private Feedback feedback(FeedbackStatus status) {
        Feedback feedback = new Feedback();
        feedback.setId(UUID.randomUUID());
        feedback.setResident(resident);
        feedback.setApartment(apartment());
        feedback.setTitle("Rò nước");
        feedback.setContent("Kiểm tra đường ống");
        feedback.setCategory("MAINTENANCE");
        feedback.setStatus(status);
        return feedback;
    }

    private Apartment apartment() {
        Apartment apartment = Apartment.builder().apartmentNumber("A101").block("A").owner(resident).build();
        apartment.setId(UUID.randomUUID());
        return apartment;
    }

    private FeedbackCreateRequest request() {
        return FeedbackCreateRequest.builder().apartmentNumber(" A101 ").title(" Rò nước ")
                .content(" Kiểm tra đường ống ").category(FeedbackCategory.MAINTENANCE).build();
    }

    private FeedbackStatusUpdateRequest progress(FeedbackStatus status, String response) {
        return FeedbackStatusUpdateRequest.builder().status(status).response(response).build();
    }

    private User user(String username, UserRole role) {
        User user = User.builder().username(username).role(role).password("not-for-api").build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), "", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        lenient().when(users.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
    }
}
