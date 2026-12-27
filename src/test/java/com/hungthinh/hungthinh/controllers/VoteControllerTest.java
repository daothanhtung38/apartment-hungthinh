package com.hungthinh.hungthinh.controllers;

import com.hungthinh.hungthinh.exceptions.GlobalExceptionHandler;
import com.hungthinh.hungthinh.mapper.VoteMapper;
import com.hungthinh.hungthinh.models.configunation.SecurityConfig;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import com.hungthinh.hungthinh.models.security.JwtAuthenticationFilter;
import com.hungthinh.hungthinh.models.security.JwtTokenProvider;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.implement.VoteService;
import com.hungthinh.hungthinh.services.interfaces.IVoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(classes = {VoteControllerTest.TestConfig.class, SecurityConfig.class})
@WithMockUser(username = "manager", roles = "MANAGER")
class VoteControllerTest {
    private static final String BASE = "/api/votes";
    private static final UUID ID = UUID.fromString("23122523-0000-4000-8000-000000000040");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    @Autowired private WebApplicationContext context;
    @Autowired private VoteRepository votes;
    @Autowired private VoteOptionRepository options;
    @Autowired private VoteRecordRepository records;
    @Autowired private ApartmentRepository apartments;
    @Autowired private ResidentRepository residents;
    @Autowired private UserRepository users;
    private MockMvc mvc;
    private User manager;
    private User resident;
    private User roommate;
    private Apartment home;
    private Apartment otherHome;
    private Vote vote;
    private List<VoteRecord> ballots;

    @BeforeEach
    void setUp() {
        reset(votes, options, records, apartments, residents, users);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        manager = account("manager", UserRole.MANAGER);
        account("admin", UserRole.ADMIN);
        resident = account("resident", UserRole.RESIDENT);
        roommate = account("roommate", UserRole.RESIDENT);
        account("tech", UserRole.TECHNICIAN);
        account("accountant", UserRole.ACCOUNTANT);
        home = apartment("A101", resident);
        otherHome = apartment("A102", resident);
        when(apartments.findById(home.getId())).thenReturn(Optional.of(home));
        when(apartments.findById(otherHome.getId())).thenReturn(Optional.of(otherHome));
        when(apartments.findVotingApartments(resident.getId())).thenReturn(List.of(home, otherHome));
        when(apartments.findVotingApartments(roommate.getId())).thenReturn(List.of(home));
        when(residents.existsByUserIdAndApartmentId(roommate.getId(), home.getId())).thenReturn(true);
        vote = new Vote();
        vote.setId(ID);
        vote.setTitle("Biểu quyết");
        vote.setCreatedBy(manager);
        vote.setStartDate(NOW.minusHours(1));
        vote.setEndDate(NOW.plusHours(1));
        vote.setVoteType(VoteType.SINGLE_CHOICE);
        addOption("A"); addOption("B"); addOption("C");
        ballots = new ArrayList<>();
        when(votes.findByIdForUpdate(ID)).thenAnswer(invocation -> Optional.ofNullable(vote));
        when(votes.findWithDetailsById(ID)).thenAnswer(invocation -> Optional.ofNullable(vote));
        when(options.findByVoteIdOrderByDisplayOrderAscIdAsc(ID)).thenAnswer(invocation -> vote.getOptions());
        when(votes.saveAndFlush(any())).thenAnswer(invocation -> {
            vote = invocation.getArgument(0);
            vote.setId(ID);
            for (VoteOption option : vote.getOptions()) if (option.getId() == null) option.setId(UUID.randomUUID());
            return vote;
        });
        doAnswer(invocation -> { vote = null; return null; }).when(votes).delete(any(Vote.class));
        when(records.existsByVoteId(ID)).thenAnswer(invocation -> !ballots.isEmpty());
        when(records.existsByVoteIdAndVoterId(eq(ID), any(UUID.class))).thenAnswer(invocation -> ballots.stream()
                .anyMatch(ballot -> ballot.getVoter().getId().equals(invocation.getArgument(1))));
        when(records.existsByVoteIdAndApartmentId(eq(ID), any(UUID.class))).thenAnswer(invocation -> ballots.stream()
                .anyMatch(ballot -> ballot.getApartment().getId().equals(invocation.getArgument(1))));
        when(records.saveAndFlush(any())).thenAnswer(invocation -> {
            VoteRecord ballot = invocation.getArgument(0);
            ballot.setId(UUID.randomUUID());
            ballots.add(ballot);
            return ballot;
        });
        when(records.countByVoteId(ID)).thenAnswer(invocation -> (long) ballots.size());
        when(records.countOptions(ID)).thenAnswer(invocation -> {
            Map<UUID, Long> counts = ballots.stream().flatMap(ballot -> ballot.getSelectedOptions().stream())
                    .collect(Collectors.groupingBy(VoteOption::getId, Collectors.counting()));
            return counts.entrySet().stream().map(entry -> (VoteRecordRepository.OptionCount) new VoteRecordRepository.OptionCount() {
                public UUID getOptionId() { return entry.getKey(); }
                public Long getVoteCount() { return entry.getValue(); }
            }).toList();
        });
        when(records.findMyBallot(eq(ID), any(UUID.class))).thenAnswer(invocation -> ballots.stream()
                .filter(ballot -> ballot.getVoter().getId().equals(invocation.getArgument(1))).findFirst());
    }

    @ParameterizedTest
    @EnumSource(VoteType.class)
    void completeWorkflowSupportsAllThreeBallotTypes(VoteType type) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(createBody(type)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(ID.toString()));
        assertEquals(VoteStatus.DRAFT, vote.getStatus());
        assertEquals(type == VoteType.YES_NO ? 2 : 3, vote.getOptions().size());
        mvc.perform(get(BASE + "/" + ID).with(user("resident").roles("RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(post(BASE + "/" + ID + "/ballots").with(user("resident").roles("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(ballotBody(type, home)))
                .andExpect(status().isOk());
        assertEquals(1, ballots.size());
        mvc.perform(get(BASE + "/" + ID + "/my-vote").with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.hasVoted").value(true))
                .andExpect(jsonPath("$.data.apartmentId").value(home.getId().toString()));
        mvc.perform(get(BASE + "/" + ID + "/results").with(user("resident").roles("RESIDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/" + ID + "/results").with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalBallots").value(1))
                .andExpect(jsonPath("$.data.totalSelections").value(type == VoteType.MULTIPLE_CHOICE ? 2 : 1))
                .andExpect(jsonPath("$.data.options[0].percentage").value(100))
                .andExpect(jsonPath("$.data.voters").doesNotExist())
                .andExpect(jsonPath("$.data.options[0].voterId").doesNotExist());
    }

    @Test
    void accountAndApartmentCannotVoteAgainEvenUsingDifferentRepresentatives() throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        cast("resident", home).andExpect(status().isOk());
        cast("resident", otherHome).andExpect(status().isBadRequest());
        cast("roommate", home).andExpect(status().isBadRequest());
        assertEquals(1, ballots.size());
        mvc.perform(get(BASE + "/" + ID + "/my-vote").with(user("roommate").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.hasVoted").value(false));
    }

    @Test
    void linkedTenantCanVoteButCannotUseAnUnrelatedApartment() throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        cast("roommate", otherHome).andExpect(status().isForbidden());
        cast("roommate", home).andExpect(status().isOk());
        assertSame(roommate, ballots.getFirst().getVoter());
        mvc.perform(get(BASE + "/my-apartments").with(user("roommate").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(home.getId().toString()));
    }

    @Test
    void expiredPollBlocksNewBallotsAndExposesCompletedStatusAndZeroResults() throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        vote.setEndDate(NOW);
        cast("resident", home).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/" + ID).with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.votingOpen").value(false));
        mvc.perform(get(BASE + "/" + ID + "/results").with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalBallots").value(0))
                .andExpect(jsonPath("$.data.options[0].percentage").value(0));
    }

    @Test
    void upcomingActivePollIsVisibleButNotOpenForBallots() throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        vote.setStartDate(NOW.plusMinutes(1));
        cast("resident", home).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/" + ID).with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.votingOpen").value(false))
                .andExpect(jsonPath("$.data.voteRecords").doesNotExist());
    }

    @Test
    void draftsCanBeReplacedAndDeletedButPublishedPollsCannot() throws Exception {
        mvc.perform(put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(createBody(VoteType.YES_NO)))
                .andExpect(status().isOk());
        assertEquals(VoteType.YES_NO, vote.getVoteType());
        assertSame(manager, vote.getCreatedBy());
        vote.setStatus(VoteStatus.ACTIVE);
        mvc.perform(delete(BASE + "/" + ID)).andExpect(status().isBadRequest());
        vote.setStatus(VoteStatus.DRAFT);
        mvc.perform(delete(BASE + "/" + ID)).andExpect(status().isOk());
        assertNull(vote);
    }

    @Test
    void residentListNeverIncludesDraftScopeAndMetadataContainsNoPasswords() throws Exception {
        mvc.perform(get(BASE).with(user("resident").roles("RESIDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        verify(votes).search(null, null, false, NOW);
        mvc.perform(get(BASE).with(user("resident").roles("RESIDENT")).param("status", "DRAFT"))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE).param("status", "ACTIVE").param("voteType", "SINGLE_CHOICE"))
                .andExpect(status().isOk());
        verify(votes).search(VoteStatus.ACTIVE, VoteType.SINGLE_CHOICE, true, NOW);
        mvc.perform(get(BASE + "/" + ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdByUsername").value("manager"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "",
            "{\"title\":\" \",\"startDate\":\"2026-12-24T11:00:00\",\"endDate\":\"2026-12-24T13:00:00\",\"voteType\":\"YES_NO\"}",
            "{\"title\":\"T\",\"startDate\":\"2026-12-24T11:00:00\",\"endDate\":\"2026-12-24T11:00:00\",\"voteType\":\"YES_NO\"}",
            "{\"title\":\"T\",\"startDate\":\"bad-date\",\"endDate\":\"2026-12-24T13:00:00\",\"voteType\":\"YES_NO\"}",
            "{\"title\":\"T\",\"startDate\":\"2026-12-24T11:00:00\",\"endDate\":\"2026-12-24T13:00:00\",\"voteType\":\"SINGLE_CHOICE\",\"options\":[\"A\",\" a \"]}"})
    void invalidDraftBodiesReturnBadRequest(String body) throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(false));
        verify(votes, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"apartmentId\":\"bad-id\"}", "{\"apartmentId\":null}"})
    void invalidBallotBodyReturnsBadRequest(String body) throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        mvc.perform(post(BASE + "/" + ID + "/ballots").with(user("resident").roles("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertTrue(ballots.isEmpty());
    }

    @Test
    void foreignOptionIdDoesNotRecordAnyBallot() throws Exception {
        vote.setStatus(VoteStatus.ACTIVE);
        mvc.perform(post(BASE + "/" + ID + "/ballots").with(user("resident").roles("RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apartmentId\":\"" + home.getId()
                                + "\",\"selectedOptionId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        assertTrue(ballots.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bad-id", "?status=INVALID", "?voteType=INVALID"})
    void invalidParametersReturnBadRequest(String suffix) throws Exception {
        mvc.perform(get(BASE + suffix)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({"resident,RESIDENT,create", "resident,RESIDENT,update", "resident,RESIDENT,delete", "resident,RESIDENT,status",
            "manager,MANAGER,cast", "manager,MANAGER,my-vote", "manager,MANAGER,apartments",
            "tech,TECHNICIAN,list", "tech,TECHNICIAN,detail", "tech,TECHNICIAN,results", "tech,TECHNICIAN,cast",
            "accountant,ACCOUNTANT,list", "accountant,ACCOUNTANT,cast"})
    void roleRestrictionsPreventManagementAndVoterImpersonation(String username, String role, String operation) throws Exception {
        mvc.perform(request(operation).with(user(username).roles(role))).andExpect(status().isForbidden());
        assertTrue(ballots.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "update", "delete", "status", "list", "detail", "cast", "my-vote", "results", "apartments"})
    @WithAnonymousUser
    void anonymousRequestsAreRejected(String operation) throws Exception {
        mvc.perform(request(operation)).andExpect(status().is4xxClientError());
        assertTrue(ballots.isEmpty());
    }

    private org.springframework.test.web.servlet.ResultActions cast(String username, Apartment apartment) throws Exception {
        return mvc.perform(post(BASE + "/" + ID + "/ballots").with(user(username).roles("RESIDENT"))
                .contentType(MediaType.APPLICATION_JSON).content(ballotBody(vote.getVoteType(), apartment)));
    }

    private MockHttpServletRequestBuilder request(String operation) {
        return switch (operation) {
            case "create" -> post(BASE).contentType(MediaType.APPLICATION_JSON).content(createBody(VoteType.YES_NO));
            case "update" -> put(BASE + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(createBody(VoteType.YES_NO));
            case "delete" -> delete(BASE + "/" + ID);
            case "status" -> patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}");
            case "list" -> get(BASE);
            case "detail" -> get(BASE + "/" + ID);
            case "cast" -> post(BASE + "/" + ID + "/ballots").contentType(MediaType.APPLICATION_JSON).content(ballotBody(vote.getVoteType(), home));
            case "my-vote" -> get(BASE + "/" + ID + "/my-vote");
            case "results" -> get(BASE + "/" + ID + "/results");
            case "apartments" -> get(BASE + "/my-apartments");
            default -> throw new IllegalArgumentException(operation);
        };
    }

    private String createBody(VoteType type) {
        return "{\"title\":\"Khảo sát\",\"startDate\":\"2026-12-24T11:00:00\",\"endDate\":\"2026-12-24T13:00:00\",\"voteType\":\""
                + type + "\"" + (type == VoteType.YES_NO ? "" : ",\"options\":[\"A\",\"B\",\"C\"]") + "}";
    }

    private String ballotBody(VoteType type, Apartment apartment) {
        String prefix = "{\"apartmentId\":\"" + apartment.getId() + "\",";
        return prefix + switch (type) {
            case YES_NO -> "\"voteValue\":\"YES\"}";
            case SINGLE_CHOICE -> "\"selectedOptionId\":\"" + vote.getOptions().getFirst().getId() + "\"}";
            case MULTIPLE_CHOICE -> "\"selectedOptionIds\":[\"" + vote.getOptions().get(0).getId() + "\",\"" + vote.getOptions().get(1).getId() + "\"]}";
        };
    }

    private void addOption(String label) {
        VoteOption option = new VoteOption();
        option.setId(UUID.randomUUID());
        option.setVote(vote);
        option.setOptionText(label);
        option.setDisplayOrder(vote.getOptions().size() + 1);
        vote.getOptions().add(option);
    }

    private Apartment apartment(String number, User owner) {
        Apartment apartment = Apartment.builder().apartmentNumber(number).block("A").floor(1).owner(owner).build();
        apartment.setId(UUID.randomUUID());
        return apartment;
    }

    private User account(String username, UserRole role) {
        User user = User.builder().username(username).role(role).password("not-for-api").build();
        user.setId(UUID.randomUUID());
        when(users.findByUsername(username)).thenReturn(Optional.of(user));
        return user;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean VoteRepository votes() { return mock(VoteRepository.class); }
        @Bean VoteOptionRepository options() { return mock(VoteOptionRepository.class); }
        @Bean VoteRecordRepository records() { return mock(VoteRecordRepository.class); }
        @Bean ApartmentRepository apartments() { return mock(ApartmentRepository.class); }
        @Bean ResidentRepository residents() { return mock(ResidentRepository.class); }
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean IVoteService service(VoteRepository votes, VoteOptionRepository options, VoteRecordRepository records,
                ApartmentRepository apartments, ResidentRepository residents, UserRepository users) {
            return new VoteService(votes, options, records, apartments, residents, users, Mappers.getMapper(VoteMapper.class), CLOCK, com.hungthinh.hungthinh.redis.RedisDataCache.disabled());
        }
        @Bean VoteController controller(IVoteService service) { return new VoteController(service); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(mock(JwtTokenProvider.class), mock(UserDetailsService.class));
        }
        @Bean AuthenticationProvider authenticationProvider() { return mock(AuthenticationProvider.class); }
    }
}
