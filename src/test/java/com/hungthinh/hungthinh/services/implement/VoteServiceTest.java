package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.VoteMapper;
import com.hungthinh.hungthinh.models.dtos.vote.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.repositories.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VoteServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"), ZONE);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    @Mock private VoteRepository votes;
    @Mock private VoteOptionRepository options;
    @Mock private VoteRecordRepository records;
    @Mock private ApartmentRepository apartments;
    @Mock private ResidentRepository residents;
    @Mock private UserRepository users;
    private VoteService service;
    private User manager;
    private User resident;

    @BeforeEach
    void setUp() {
        service = service(CLOCK);
        manager = user("manager", UserRole.MANAGER);
        resident = user("resident", UserRole.RESIDENT);
        authenticate(manager);
    }

    @AfterEach
    void cleanup() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @EnumSource(VoteType.class)
    void creationUsesDraftAndBuildsOrderedOptionsWithSafeEntityRelationships(VoteType type) {
        VoteCreateRequest request = request(type);
        when(votes.saveAndFlush(any())).thenAnswer(invocation -> {
            Vote vote = invocation.getArgument(0);
            vote.setId(UUID.randomUUID());
            return vote;
        });
        var result = service.createVote(request);
        assertTrue(result.isStatus());
        assertNotNull(result.getData());
        ArgumentCaptor<Vote> saved = ArgumentCaptor.forClass(Vote.class);
        verify(votes).saveAndFlush(saved.capture());
        Vote vote = saved.getValue();
        assertEquals(VoteStatus.DRAFT, vote.getStatus());
        assertSame(manager, vote.getCreatedBy());
        assertEquals("Tiêu đề", vote.getTitle());
        assertEquals(type == VoteType.YES_NO ? List.of("Có", "Không") : List.of("A", "B", "C"),
                vote.getOptions().stream().map(VoteOption::getOptionText).toList());
        assertSame(vote, vote.getOptions().getFirst().getVote());
        assertEquals(1, vote.getOptions().getFirst().getDisplayOrder());
        assertDoesNotThrow(vote::hashCode);
        assertDoesNotThrow(vote.getOptions().getFirst()::hashCode);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "blank", "dates", "duplicate", "empty", "tooMany", "long", "yesOptions"})
    void invalidDraftsAreRejected(String scenario) {
        VoteCreateRequest request = request(VoteType.SINGLE_CHOICE);
        switch (scenario) {
            case "null" -> request = null;
            case "blank" -> request.setTitle(" ");
            case "dates" -> request.setEndDate(request.getStartDate());
            case "duplicate" -> request.setOptions(List.of(" A ", "a"));
            case "empty" -> request.setOptions(List.of("A"));
            case "tooMany" -> request.setOptions(java.util.stream.IntStream.range(0, 51).mapToObj(Integer::toString).toList());
            case "long" -> request.setOptions(List.of("a".repeat(501), "B"));
            case "yesOptions" -> request.setVoteType(VoteType.YES_NO);
            default -> throw new IllegalArgumentException(scenario);
        }
        VoteCreateRequest invalid = request;
        assertThrows(UserMessageException.class, () -> service.createVote(invalid));
        verifyNoInteractions(votes);
    }

    @Test
    void draftUpdateReplacesOptionsPreservesCreatorAndDeleteRequiresNoRecords() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.DRAFT);
        UUID originalCreator = vote.getCreatedBy().getId();
        service.updateDraft(vote.getId(), request(VoteType.YES_NO));
        assertEquals(List.of("Có", "Không"), vote.getOptions().stream().map(VoteOption::getOptionText).toList());
        assertEquals(originalCreator, vote.getCreatedBy().getId());
        assertEquals(VoteStatus.DRAFT, vote.getStatus());
        when(records.existsByVoteId(vote.getId())).thenReturn(true);
        assertThrows(UserMessageException.class, () -> service.deleteDraft(vote.getId()));
        verify(votes, never()).delete(any(Vote.class));
    }

    @Test
    void openCloseAndExpiryNeverAllowReopeningOrCancellingFinishedResults() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.DRAFT);
        service.updateStatus(vote.getId(), status(VoteStatus.ACTIVE));
        assertEquals(VoteStatus.ACTIVE, vote.getStatus());
        vote.setEndDate(NOW);
        assertThrows(UserMessageException.class, () -> service.updateStatus(vote.getId(), status(VoteStatus.CANCELLED)));
        service.updateStatus(vote.getId(), status(VoteStatus.COMPLETED));
        assertThrows(UserMessageException.class, () -> service.updateStatus(vote.getId(), status(VoteStatus.ACTIVE)));
        assertThrows(UserMessageException.class, () -> service.updateDraft(vote.getId(), request(VoteType.SINGLE_CHOICE)));
        assertThrows(UserMessageException.class, () -> service.deleteDraft(vote.getId()));
    }

    @Test
    void openingRequiresFutureDeadlineAndValidOptions() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.DRAFT);
        vote.setEndDate(NOW);
        assertThrows(UserMessageException.class, () -> service.updateStatus(vote.getId(), status(VoteStatus.ACTIVE)));
        vote.setEndDate(NOW.plusHours(1));
        vote.getOptions().clear();
        assertThrows(UserMessageException.class, () -> service.updateStatus(vote.getId(), status(VoteStatus.ACTIVE)));
    }

    @ParameterizedTest
    @EnumSource(VoteType.class)
    void castsOneBallotWithCorrectSelectionsForAllTypes(VoteType type) {
        Vote vote = locked(type, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        VoteCastRequest request = ballot(vote, apartment);
        when(records.saveAndFlush(any())).thenAnswer(invocation -> {
            VoteRecord record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });
        authenticate(resident);
        assertNotNull(service.castVote(vote.getId(), request).getData());
        ArgumentCaptor<VoteRecord> saved = ArgumentCaptor.forClass(VoteRecord.class);
        verify(records).saveAndFlush(saved.capture());
        VoteRecord record = saved.getValue();
        assertSame(resident, record.getVoter());
        assertSame(apartment, record.getApartment());
        assertEquals(type == VoteType.MULTIPLE_CHOICE ? 2 : 1, record.getSelectedOptions().size());
        assertEquals(type == VoteType.YES_NO ? "YES" : null, record.getVoteValue());
        if (type == VoteType.MULTIPLE_CHOICE) {
            assertNull(record.getSelectedOption());
        } else {
            assertEquals(vote.getOptions().getFirst(), record.getSelectedOption());
        }
        assertDoesNotThrow(record::hashCode);
    }

    @Test
    void linkedResidentCanVoteButCannotUseAnUnrelatedApartment() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        apartment.setOwner(manager);
        authenticate(resident);
        assertThrows(AccessDeniedException.class, () -> service.castVote(vote.getId(), ballot(vote, apartment)));
        when(residents.existsByUserIdAndApartmentId(resident.getId(), apartment.getId())).thenReturn(true);
        assertTrue(service.castVote(vote.getId(), ballot(vote, apartment)).isStatus());
    }

    @ParameterizedTest
    @CsvSource({"YES,1", "NO,2"})
    void booleanBallotsSelectCorrectCanonicalOption(String value, int order) {
        Vote vote = locked(VoteType.YES_NO, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        var request = VoteCastRequest.builder().apartmentId(apartment.getId()).voteValue(value).build();
        authenticate(resident);
        service.castVote(vote.getId(), request);
        verify(records).saveAndFlush(argThat(record -> value.equals(record.getVoteValue())
                && record.getSelectedOption().getDisplayOrder() == order
                && record.getSelectedOptions().size() == 1));
    }

    @Test
    void bothPersonAndApartmentLimitsAreCheckedBeforeInsert() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        authenticate(resident);
        when(records.existsByVoteIdAndVoterId(vote.getId(), resident.getId())).thenReturn(true);
        assertThrows(UserMessageException.class, () -> service.castVote(vote.getId(), ballot(vote, apartment)));
        when(records.existsByVoteIdAndVoterId(vote.getId(), resident.getId())).thenReturn(false);
        when(records.existsByVoteIdAndApartmentId(vote.getId(), apartment.getId())).thenReturn(true);
        assertThrows(UserMessageException.class, () -> service.castVote(vote.getId(), ballot(vote, apartment)));
        verify(records, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @CsvSource({"0,60,true", "1,60,false", "-60,0,false"})
    void exactVotingWindowIncludesStartButExcludesEnd(int startOffset, int endOffset, boolean allowed) {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        vote.setStartDate(NOW.plusSeconds(startOffset));
        vote.setEndDate(NOW.plusSeconds(endOffset));
        Apartment apartment = Apartment.builder().owner(resident).build();
        apartment.setId(UUID.randomUUID());
        if (allowed) {
            when(apartments.findById(apartment.getId())).thenReturn(Optional.of(apartment));
        }
        authenticate(resident);
        if (allowed) {
            assertTrue(service.castVote(vote.getId(), ballot(vote, apartment)).isStatus());
        } else {
            assertThrows(UserMessageException.class, () -> service.castVote(vote.getId(), ballot(vote, apartment)));
            verify(records, never()).saveAndFlush(any());
        }
    }

    @Test
    void deadlineIsCheckedAfterAcquiringParentLockAndDatabaseConflictsBecomeUserErrors() {
        Vote vote = poll(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        Clock clock = mock(Clock.class);
        when(clock.getZone()).thenReturn(ZONE);
        when(votes.findByIdForUpdate(vote.getId())).thenAnswer(invocation -> {
            when(clock.instant()).thenReturn(vote.getEndDate().atZone(ZONE).toInstant());
            return Optional.of(vote);
        });
        authenticate(resident);
        assertThrows(UserMessageException.class, () -> service(clock).castVote(vote.getId(),
                VoteCastRequest.builder().apartmentId(UUID.randomUUID()).selectedOptionId(vote.getOptions().getFirst().getId()).build()));
        verify(records, never()).saveAndFlush(any());
    }

    @Test
    void databaseDuplicateBackstopDoesNotReturnSuccess() {
        Vote vote = locked(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        when(records.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        authenticate(resident);
        assertThrows(UserMessageException.class, () -> service.castVote(vote.getId(), ballot(vote, apartment)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SINGLE_FOREIGN", "SINGLE_MIXED", "MULTI_EMPTY", "MULTI_DUPLICATE", "MULTI_NULL", "MULTI_FOREIGN", "YES_INVALID", "YES_MIXED"})
    void invalidOrCrossPollSelectionsAreRejected(String scenario) {
        VoteType type = scenario.startsWith("MULTI") ? VoteType.MULTIPLE_CHOICE
                : scenario.startsWith("YES") ? VoteType.YES_NO : VoteType.SINGLE_CHOICE;
        Vote vote = locked(type, VoteStatus.ACTIVE);
        Apartment apartment = ownedApartment();
        var request = ballot(vote, apartment);
        switch (scenario) {
            case "SINGLE_FOREIGN" -> request.setSelectedOptionId(UUID.randomUUID());
            case "SINGLE_MIXED" -> request.setVoteValue("YES");
            case "MULTI_EMPTY" -> request.setSelectedOptionIds(List.of());
            case "MULTI_DUPLICATE" -> request.setSelectedOptionIds(List.of(vote.getOptions().getFirst().getId(), vote.getOptions().getFirst().getId()));
            case "MULTI_NULL" -> request.setSelectedOptionIds(Arrays.asList((UUID) null));
            case "MULTI_FOREIGN" -> request.setSelectedOptionIds(List.of(UUID.randomUUID()));
            case "YES_INVALID" -> request.setVoteValue("MAYBE");
            case "YES_MIXED" -> request.setSelectedOptionId(vote.getOptions().getFirst().getId());
            default -> throw new IllegalArgumentException(scenario);
        }
        authenticate(resident);
        assertThrows(UserMessageException.class, () -> service.castVote(vote.getId(), request));
        verify(records, never()).saveAndFlush(any());
    }

    @Test
    void resultsCountBallotsSeparatelyFromMultipleSelectionsAndKeepZeroOptions() {
        Vote vote = poll(VoteType.MULTIPLE_CHOICE, VoteStatus.ACTIVE);
        when(votes.findWithDetailsById(vote.getId())).thenReturn(Optional.of(vote));
        when(records.countByVoteId(vote.getId())).thenReturn(2L);
        when(records.countOptions(vote.getId())).thenReturn(List.of(count(vote.getOptions().get(0).getId(), 2), count(vote.getOptions().get(1).getId(), 1)));
        VoteResultResponse result = service.getResults(vote.getId()).getData();
        assertEquals(2, result.totalBallots());
        assertEquals(3, result.totalSelections());
        assertEquals(new BigDecimal("100.00"), result.options().get(0).percentage());
        assertEquals(new BigDecimal("50.00"), result.options().get(1).percentage());
        assertEquals(new BigDecimal("0.00"), result.options().get(2).percentage());
    }

    @Test
    void residentsSeeResultsAfterDeadlineButNotDuringVotingOrCancellation() {
        Vote vote = poll(VoteType.YES_NO, VoteStatus.ACTIVE);
        when(votes.findWithDetailsById(vote.getId())).thenReturn(Optional.of(vote));
        authenticate(resident);
        assertThrows(AccessDeniedException.class, () -> service.getResults(vote.getId()));
        vote.setEndDate(NOW);
        var result = service.getResults(vote.getId()).getData();
        assertEquals(VoteStatus.COMPLETED, result.status());
        assertEquals(0, result.totalBallots());
        assertEquals(new BigDecimal("0.00"), result.options().getFirst().percentage());
        assertEquals("YES", result.options().getFirst().voteValue());
        vote.setStatus(VoteStatus.CANCELLED);
        assertThrows(AccessDeniedException.class, () -> service.getResults(vote.getId()));
    }

    @Test
    void personalBallotDoesNotExposeOtherVotersAndDraftsAreHidden() {
        Vote vote = poll(VoteType.YES_NO, VoteStatus.ACTIVE);
        when(votes.findWithDetailsById(vote.getId())).thenReturn(Optional.of(vote));
        authenticate(resident);
        assertFalse(service.getMyVote(vote.getId()).getData().hasVoted());
        VoteRecord record = new VoteRecord();
        record.setApartment(ownedApartment());
        record.setVoteValue("YES");
        record.setSelectedOptions(new LinkedHashSet<>(List.of(vote.getOptions().getFirst())));
        when(records.findMyBallot(vote.getId(), resident.getId())).thenReturn(Optional.of(record));
        var personal = service.getMyVote(vote.getId()).getData();
        assertTrue(personal.hasVoted());
        assertEquals(List.of(vote.getOptions().getFirst().getId()), personal.selectedOptionIds());
        vote.setStatus(VoteStatus.DRAFT);
        assertThrows(AccessDeniedException.class, () -> service.getVote(vote.getId()));
        assertThrows(AccessDeniedException.class, () -> service.getVotes(VoteStatus.DRAFT, null));
    }

    @Test
    void listUsesEffectiveStatusAndDoesNotReportUpcomingOrExpiredPollAsOpen() {
        Vote vote = poll(VoteType.SINGLE_CHOICE, VoteStatus.ACTIVE);
        when(votes.search(null, null, false, NOW)).thenReturn(List.of(vote));
        authenticate(resident);
        vote.setStartDate(NOW.plusMinutes(1));
        assertFalse(service.getVotes(null, null).getData().getFirst().isVotingOpen());
        vote.setEndDate(NOW);
        var result = service.getVotes(null, null).getData().getFirst();
        assertEquals(VoteStatus.COMPLETED, result.getStatus());
        assertFalse(result.isVotingOpen());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"RESIDENT", "TECHNICIAN", "ACCOUNTANT"})
    void nonManagersCannotCreateOpenOrDeletePolls(UserRole role) {
        authenticate(user("other", role));
        assertThrows(AccessDeniedException.class, () -> service.createVote(request(VoteType.YES_NO)));
        assertThrows(AccessDeniedException.class, () -> service.updateStatus(UUID.randomUUID(), status(VoteStatus.ACTIVE)));
        assertThrows(AccessDeniedException.class, () -> service.deleteDraft(UUID.randomUUID()));
        verifyNoInteractions(votes);
    }

    @Test
    void onlyResidentsCanCastAndAnonymousCannotRead() {
        assertThrows(AccessDeniedException.class, () -> service.castVote(UUID.randomUUID(), null));
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.getVotes(null, null));
    }

    private VoteService service(Clock clock) {
        return new VoteService(votes, options, records, apartments, residents, users, Mappers.getMapper(VoteMapper.class), clock, com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
    }

    private Vote locked(VoteType type, VoteStatus status) {
        Vote vote = poll(type, status);
        when(votes.findByIdForUpdate(vote.getId())).thenReturn(Optional.of(vote));
        lenient().when(options.findByVoteIdOrderByDisplayOrderAscIdAsc(vote.getId())).thenReturn(vote.getOptions());
        return vote;
    }

    private Vote poll(VoteType type, VoteStatus status) {
        Vote vote = new Vote();
        vote.setId(UUID.randomUUID());
        vote.setTitle("Tiêu đề");
        vote.setCreatedBy(manager);
        vote.setStartDate(NOW.minusHours(1));
        vote.setEndDate(NOW.plusHours(1));
        vote.setVoteType(type);
        vote.setStatus(status);
        List<String> labels = type == VoteType.YES_NO ? List.of("Có", "Không") : List.of("A", "B", "C");
        for (int index = 0; index < labels.size(); index++) {
            VoteOption option = new VoteOption();
            option.setId(UUID.randomUUID());
            option.setVote(vote);
            option.setOptionText(labels.get(index));
            option.setDisplayOrder(index + 1);
            vote.getOptions().add(option);
        }
        return vote;
    }

    private Apartment ownedApartment() {
        Apartment apartment = Apartment.builder().apartmentNumber("A101").owner(resident).block("A").floor(1).build();
        apartment.setId(UUID.randomUUID());
        lenient().when(apartments.findById(apartment.getId())).thenReturn(Optional.of(apartment));
        return apartment;
    }

    private VoteCastRequest ballot(Vote vote, Apartment apartment) {
        var request = VoteCastRequest.builder().apartmentId(apartment.getId()).build();
        switch (vote.getVoteType()) {
            case YES_NO -> request.setVoteValue(" yes ");
            case SINGLE_CHOICE -> request.setSelectedOptionId(vote.getOptions().getFirst().getId());
            case MULTIPLE_CHOICE -> request.setSelectedOptionIds(List.of(vote.getOptions().get(0).getId(), vote.getOptions().get(2).getId()));
        }
        return request;
    }

    private VoteCreateRequest request(VoteType type) {
        return VoteCreateRequest.builder().title(" Tiêu đề ").startDate(NOW.minusHours(1)).endDate(NOW.plusHours(1))
                .voteType(type).options(type == VoteType.YES_NO ? null : List.of(" A ", "B", "C")).build();
    }

    private VoteStatusUpdateRequest status(VoteStatus status) {
        return VoteStatusUpdateRequest.builder().status(status).build();
    }

    private VoteRecordRepository.OptionCount count(UUID id, long count) {
        return new VoteRecordRepository.OptionCount() {
            public UUID getOptionId() { return id; }
            public Long getVoteCount() { return count; }
        };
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
