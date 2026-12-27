package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.redis.InvalidateCaches;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.VoteMapper;
import com.hungthinh.hungthinh.models.dtos.vote.*;
import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.entities.enums.VoteStatus;
import com.hungthinh.hungthinh.models.entities.enums.VoteType;
import com.hungthinh.hungthinh.models.global.ApiResult;
import com.hungthinh.hungthinh.repositories.*;
import com.hungthinh.hungthinh.services.interfaces.IVoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VoteService implements IVoteService {
    private final VoteRepository voteRepository;
    private final VoteOptionRepository optionRepository;
    private final VoteRecordRepository recordRepository;
    private final ApartmentRepository apartmentRepository;
    private final ResidentRepository residentRepository;
    private final UserRepository userRepository;
    private final VoteMapper voteMapper;
    private final Clock deviceClock;
    private final com.hungthinh.hungthinh.redis.RedisDataCache cache;

    @Override
    @Transactional
    @InvalidateCaches({"votes"})
    public ApiResult<UUID> createVote(VoteCreateRequest request) {
        User creator = requireManagement();
        List<String> options = validateDraft(request);
        Vote vote = voteMapper.toEntity(request);
        normalizeDetails(vote);
        vote.setCreatedBy(creator);
        replaceOptions(vote, options);
        voteRepository.saveAndFlush(vote);
        return ApiResult.success(vote.getId(), "Tạo bản nháp biểu quyết thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"votes"})
    public ApiResult<String> updateDraft(UUID id, VoteCreateRequest request) {
        requireManagement();
        List<String> options = validateDraft(request);
        Vote vote = lockVote(id);
        requireEditableDraft(vote);
        voteMapper.updateDraft(request, vote);
        normalizeDetails(vote);
        replaceOptions(vote, options);
        voteRepository.saveAndFlush(vote);
        return ApiResult.success(null, "Cập nhật bản nháp biểu quyết thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"votes"})
    public ApiResult<String> deleteDraft(UUID id) {
        requireManagement();
        Vote vote = lockVote(id);
        requireEditableDraft(vote);
        voteRepository.delete(vote);
        voteRepository.flush();
        return ApiResult.success(null, "Xóa bản nháp biểu quyết thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"votes"})
    public ApiResult<String> updateStatus(UUID id, VoteStatusUpdateRequest request) {
        requireManagement();
        if (request == null || request.getStatus() == null) {
            throw new UserMessageException("Vui lòng chọn trạng thái biểu quyết");
        }
        Vote vote = lockVote(id);
        VoteStatus previous = vote.getStatus();
        VoteStatus next = request.getStatus();
        LocalDateTime now = LocalDateTime.now(deviceClock);
        if (previous == VoteStatus.DRAFT && next == VoteStatus.ACTIVE) {
            if (!vote.getEndDate().isAfter(vote.getStartDate()) || !now.isBefore(vote.getEndDate())) {
                throw new UserMessageException("Không thể mở biểu quyết có thời gian không hợp lệ hoặc đã hết hạn");
            }
            validateStoredOptions(vote, optionRepository.findByVoteIdOrderByDisplayOrderAscIdAsc(id));
        } else if (previous == VoteStatus.ACTIVE && (next == VoteStatus.COMPLETED || next == VoteStatus.CANCELLED)) {
            if (next == VoteStatus.CANCELLED && !now.isBefore(vote.getEndDate())) {
                throw new UserMessageException("Biểu quyết đã hết hạn, chỉ được chuyển sang COMPLETED");
            }
        } else {
            throw new UserMessageException("Chuyển trạng thái biểu quyết không hợp lệ");
        }
        vote.setStatus(next);
        voteRepository.saveAndFlush(vote);
        return ApiResult.success(null, "Cập nhật trạng thái biểu quyết thành công");
    }

    @Override
    public ApiResult<VoteGetResponse> getVote(UUID id) {
        User actor = currentUser();
        Vote vote = findVote(id);
        requireVisible(actor, vote);
        return ApiResult.success(toResponse(vote, LocalDateTime.now(deviceClock)), "Lấy thông tin biểu quyết thành công");
    }

    @Override
    public ApiResult<List<VoteGetResponse>> getVotes(VoteStatus status, VoteType voteType) {
        User actor = currentUser();
        if (!isManagement(actor) && status == VoteStatus.DRAFT) {
            throw new AccessDeniedException("Cư dân không được xem bản nháp biểu quyết");
        }
        LocalDateTime now = LocalDateTime.now(deviceClock);
        return ApiResult.success(voteRepository.search(status, voteType, isManagement(actor), now)
                .stream().map(vote -> toResponse(vote, now)).toList(), "Lấy danh sách biểu quyết thành công");
    }

    @Override
    @Transactional
    @InvalidateCaches({"votes"})
    public ApiResult<UUID> castVote(UUID id, VoteCastRequest request) {
        User voter = requireResident();
        if (request == null || request.getApartmentId() == null) {
            throw new UserMessageException("Vui lòng chọn căn hộ đại diện bỏ phiếu");
        }
        // All casts and status changes use the same parent lock. Check the time
        // after acquiring it so a queued request cannot bypass the deadline.
        Vote vote = lockVote(id);
        LocalDateTime now = LocalDateTime.now(deviceClock);
        if (vote.getStatus() != VoteStatus.ACTIVE || now.isBefore(vote.getStartDate()) || !now.isBefore(vote.getEndDate())) {
            throw new UserMessageException("Biểu quyết chưa mở, đã đóng hoặc ngoài thời gian bỏ phiếu");
        }
        Apartment apartment = apartmentRepository.findById(request.getApartmentId())
                .orElseThrow(() -> new UserMessageException("Căn hộ không tồn tại"));
        boolean owner = apartment.getOwner() != null && Objects.equals(apartment.getOwner().getId(), voter.getId());
        if (!owner && !residentRepository.existsByUserIdAndApartmentId(voter.getId(), apartment.getId())) {
            throw new AccessDeniedException("Chỉ được bỏ phiếu cho căn hộ đang cư trú");
        }
        if (recordRepository.existsByVoteIdAndVoterId(id, voter.getId())) {
            throw new UserMessageException("Tài khoản đã bỏ phiếu trong cuộc biểu quyết này");
        }
        if (recordRepository.existsByVoteIdAndApartmentId(id, apartment.getId())) {
            throw new UserMessageException("Căn hộ đã có người đại diện bỏ phiếu");
        }
        List<VoteOption> options = optionRepository.findByVoteIdOrderByDisplayOrderAscIdAsc(id);
        validateStoredOptions(vote, options);
        Set<VoteOption> selected = selectOptions(vote, options, request);
        VoteRecord record = new VoteRecord();
        record.setVote(vote);
        record.setVoter(voter);
        record.setApartment(apartment);
        record.setSelectedOptions(selected);
        if (vote.getVoteType() != VoteType.MULTIPLE_CHOICE) {
            record.setSelectedOption(selected.iterator().next());
        }
        if (vote.getVoteType() == VoteType.YES_NO) {
            record.setVoteValue(request.getVoteValue().trim().toUpperCase(Locale.ROOT));
        }
        try {
            recordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException exception) {
            throw new UserMessageException("Không thể ghi phiếu: tài khoản/căn hộ đã bầu hoặc dữ liệu không còn hợp lệ");
        }
        return ApiResult.success(record.getId(), "Bỏ phiếu thành công");
    }

    @Override
    public ApiResult<VoteParticipationResponse> getMyVote(UUID id) {
        User actor = requireResident();
        Vote vote = findVote(id);
        requireVisible(actor, vote);
        Optional<VoteRecord> record = recordRepository.findMyBallot(id, actor.getId());
        if (record.isEmpty()) {
            return ApiResult.success(new VoteParticipationResponse(false, null, null, List.of(), null, null), "Bạn chưa bỏ phiếu");
        }
        VoteRecord ballot = record.get();
        List<UUID> ids = ballot.getSelectedOptions().stream().sorted(optionOrder()).map(VoteOption::getId).toList();
        if (ids.isEmpty() && ballot.getSelectedOption() != null) {
            ids = List.of(ballot.getSelectedOption().getId());
        }
        return ApiResult.success(new VoteParticipationResponse(true, ballot.getApartment().getId(),
                ballot.getApartment().getApartmentNumber(), ids, ballot.getVoteValue(), ballot.getCreateTime()),
                "Lấy phiếu bầu của bạn thành công");
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResult<VoteResultResponse> getResults(UUID id) {
        // Capture the generation before the first database read in this repeatable-read transaction.
        var ticket = cache.snapshot("votes");
        User actor = currentUser();
        Vote vote = findVote(id);
        requireVisible(actor, vote);
        VoteStatus status = effectiveStatus(vote, LocalDateTime.now(deviceClock));
        if (!isManagement(actor) && status != VoteStatus.COMPLETED) {
            throw new AccessDeniedException("Cư dân chỉ xem kết quả khi biểu quyết hoàn thành");
        }
        return ApiResult.success(cache.getOrLoad(ticket, cache.key(id, status), VoteResultResponse.class,
                cache.voteTtl(status == VoteStatus.ACTIVE), () -> {
            long totalBallots = recordRepository.countByVoteId(id);
            Map<UUID, Long> counts = recordRepository.countOptions(id).stream()
                    .collect(Collectors.toMap(VoteRecordRepository.OptionCount::getOptionId, VoteRecordRepository.OptionCount::getVoteCount));
            List<VoteOptionResultResponse> results = vote.getOptions().stream().sorted(optionOrder()).map(option -> {
                long count = counts.getOrDefault(option.getId(), 0L);
                BigDecimal percentage = totalBallots == 0 ? BigDecimal.ZERO.setScale(2)
                        : BigDecimal.valueOf(count).multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(totalBallots), 2, RoundingMode.HALF_UP);
                return new VoteOptionResultResponse(option.getId(), option.getOptionText(), option.getDisplayOrder(),
                        optionValue(vote, option), count, percentage);
            }).toList();
            long totalSelections = results.stream().mapToLong(VoteOptionResultResponse::voteCount).sum();
            return new VoteResultResponse(id, vote.getTitle(), vote.getVoteType(), status, totalBallots, totalSelections, results);
        }), "Lấy kết quả biểu quyết thành công");
    }

    @Override
    public ApiResult<List<VoteApartmentResponse>> getMyApartments() {
        User actor = requireResident();
        return ApiResult.success(apartmentRepository.findVotingApartments(actor.getId()).stream()
                .map(apartment -> new VoteApartmentResponse(apartment.getId(), apartment.getApartmentNumber(),
                        apartment.getBlock(), apartment.getFloor())).toList(), "Lấy căn hộ có quyền bỏ phiếu thành công");
    }

    private Set<VoteOption> selectOptions(Vote vote, List<VoteOption> options, VoteCastRequest request) {
        List<UUID> multiple = request.getSelectedOptionIds();
        String value = normalizeText(request.getVoteValue());
        boolean hasMultiple = multiple != null && !multiple.isEmpty();
        List<UUID> ids;
        if (vote.getVoteType() == VoteType.YES_NO) {
            if (request.getSelectedOptionId() != null || hasMultiple || value == null
                    || !(value.equalsIgnoreCase("YES") || value.equalsIgnoreCase("NO"))) {
                throw new UserMessageException("YES_NO chỉ nhận voteValue là YES hoặc NO");
            }
            int order = value.equalsIgnoreCase("YES") ? 1 : 2;
            VoteOption option = options.stream().filter(candidate -> candidate.getDisplayOrder() == order).findFirst()
                    .orElseThrow(() -> new UserMessageException("Phương án Có/Không không hợp lệ"));
            return new LinkedHashSet<>(List.of(option));
        } else if (vote.getVoteType() == VoteType.SINGLE_CHOICE) {
            if (request.getSelectedOptionId() == null || hasMultiple || value != null) {
                throw new UserMessageException("SINGLE_CHOICE chỉ nhận một selectedOptionId");
            }
            ids = List.of(request.getSelectedOptionId());
        } else {
            if (request.getSelectedOptionId() != null || value != null || !hasMultiple || multiple.size() > 50) {
                throw new UserMessageException("MULTIPLE_CHOICE chỉ nhận từ 1 đến 50 selectedOptionIds");
            }
            ids = multiple;
        }
        if (ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size() != ids.size()) {
            throw new UserMessageException("Phương án chọn không được null hoặc trùng nhau");
        }
        Map<UUID, VoteOption> available = options.stream().collect(Collectors.toMap(VoteOption::getId, Function.identity()));
        if (!available.keySet().containsAll(ids)) {
            throw new UserMessageException("Phương án không thuộc cuộc biểu quyết này");
        }
        return ids.stream().map(available::get).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<String> validateDraft(VoteCreateRequest request) {
        if (request == null || request.getVoteType() == null || normalizeText(request.getTitle()) == null
                || request.getTitle().trim().length() > 200 || request.getStartDate() == null || request.getEndDate() == null
                || !request.getEndDate().isAfter(request.getStartDate())) {
            throw new UserMessageException("Vui lòng nhập đủ tiêu đề, loại biểu quyết và khoảng thời gian hợp lệ");
        }
        if (request.getDescription() != null && request.getDescription().length() > 10000) {
            throw new UserMessageException("Mô tả tối đa 10000 ký tự");
        }
        if (request.getVoteType() == VoteType.YES_NO) {
            if (request.getOptions() != null && !request.getOptions().isEmpty()) {
                throw new UserMessageException("YES_NO tự tạo hai phương án Có/Không, không nhận options");
            }
            return List.of("Có", "Không");
        }
        if (request.getOptions() == null || request.getOptions().size() < 2 || request.getOptions().size() > 50) {
            throw new UserMessageException("Biểu quyết cần từ 2 đến 50 phương án");
        }
        List<String> options = request.getOptions().stream().map(this::normalizeText).toList();
        if (options.stream().anyMatch(option -> option == null || option.length() > 500)
                || options.stream().map(option -> option.toLowerCase(Locale.ROOT)).distinct().count() != options.size()) {
            throw new UserMessageException("Phương án không được trống, trùng nhau hoặc vượt quá 500 ký tự");
        }
        return options;
    }

    private void validateStoredOptions(Vote vote, List<VoteOption> options) {
        if (options.size() < 2 || options.size() > 50
                || options.stream().anyMatch(option -> option.getId() == null || option.getDisplayOrder() == null
                    || option.getVote() == null || !Objects.equals(vote.getId(), option.getVote().getId())
                    || normalizeText(option.getOptionText()) == null)) {
            throw new UserMessageException("Các phương án biểu quyết chưa hợp lệ");
        }
        if (vote.getVoteType() == VoteType.YES_NO && (options.size() != 2
                || options.stream().map(VoteOption::getDisplayOrder).distinct().count() != 2
                || options.stream().anyMatch(option -> option.getDisplayOrder() < 1 || option.getDisplayOrder() > 2))) {
            throw new UserMessageException("YES_NO cần đúng hai phương án Có/Không");
        }
    }

    private void replaceOptions(Vote vote, List<String> labels) {
        vote.getOptions().clear();
        for (int index = 0; index < labels.size(); index++) {
            VoteOption option = new VoteOption();
            option.setVote(vote);
            option.setOptionText(labels.get(index));
            option.setDisplayOrder(index + 1);
            vote.getOptions().add(option);
        }
    }

    private VoteGetResponse toResponse(Vote vote, LocalDateTime now) {
        VoteGetResponse response = voteMapper.toResponse(vote);
        VoteStatus status = effectiveStatus(vote, now);
        response.setStatus(status);
        response.setStatusDisplay(status.getDisplayName());
        response.setVotingOpen(status == VoteStatus.ACTIVE && !now.isBefore(vote.getStartDate()) && now.isBefore(vote.getEndDate()));
        response.setOptions(vote.getOptions().stream().sorted(optionOrder())
                .map(option -> new VoteOptionResponse(option.getId(), option.getOptionText(), option.getDisplayOrder(), optionValue(vote, option)))
                .toList());
        return response;
    }

    private String optionValue(Vote vote, VoteOption option) {
        return vote.getVoteType() != VoteType.YES_NO ? null : Integer.valueOf(1).equals(option.getDisplayOrder()) ? "YES" : "NO";
    }

    private Comparator<VoteOption> optionOrder() {
        return Comparator.comparing(VoteOption::getDisplayOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(VoteOption::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private VoteStatus effectiveStatus(Vote vote, LocalDateTime now) {
        return vote.getStatus() == VoteStatus.ACTIVE && !now.isBefore(vote.getEndDate()) ? VoteStatus.COMPLETED : vote.getStatus();
    }

    private void normalizeDetails(Vote vote) {
        vote.setTitle(vote.getTitle().trim());
        vote.setDescription(normalizeText(vote.getDescription()));
    }

    private void requireEditableDraft(Vote vote) {
        if (vote.getStatus() != VoteStatus.DRAFT || recordRepository.existsByVoteId(vote.getId())) {
            throw new UserMessageException("Chỉ được sửa/xóa bản nháp chưa có phiếu bầu");
        }
    }

    private Vote findVote(UUID id) {
        requireId(id);
        return voteRepository.findWithDetailsById(id).orElseThrow(() -> new UserMessageException("Cuộc biểu quyết không tồn tại"));
    }

    private Vote lockVote(UUID id) {
        requireId(id);
        return voteRepository.findByIdForUpdate(id).orElseThrow(() -> new UserMessageException("Cuộc biểu quyết không tồn tại"));
    }

    private void requireId(UUID id) {
        if (id == null) {
            throw new UserMessageException("Vui lòng chọn cuộc biểu quyết");
        }
    }

    private void requireVisible(User actor, Vote vote) {
        if (!isManagement(actor) && vote.getStatus() == VoteStatus.DRAFT) {
            throw new AccessDeniedException("Cư dân không được xem bản nháp biểu quyết");
        }
    }

    private User requireManagement() {
        User user = currentUser();
        if (!isManagement(user)) {
            throw new AccessDeniedException("Chỉ BQL được quản lý cuộc biểu quyết");
        }
        return user;
    }

    private User requireResident() {
        User user = currentUser();
        if (user.getRole() != UserRole.RESIDENT) {
            throw new AccessDeniedException("Chỉ cư dân được bỏ phiếu và xem phiếu cá nhân");
        }
        return user;
    }

    private boolean isManagement(User user) {
        return user.getRole() == UserRole.ADMIN || user.getRole() == UserRole.MANAGER;
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Vui lòng đăng nhập");
        }
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Tài khoản không hợp lệ"));
        if (user.getId() == null || (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.MANAGER && user.getRole() != UserRole.RESIDENT)) {
            throw new AccessDeniedException("Không có quyền truy cập biểu quyết");
        }
        return user;
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
