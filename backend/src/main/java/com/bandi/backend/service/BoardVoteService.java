package com.bandi.backend.service;

import com.bandi.backend.dto.BoardVoteCreateDto;
import com.bandi.backend.dto.BoardVoteDto;
import com.bandi.backend.entity.common.Board;
import com.bandi.backend.entity.common.CmBoardType;
import com.bandi.backend.entity.common.CmBoardVote;
import com.bandi.backend.entity.common.CmBoardVoteItem;
import com.bandi.backend.entity.common.CmBoardVoteJoin;
import com.bandi.backend.entity.member.User;
import com.bandi.backend.repository.BoardRepository;
import com.bandi.backend.repository.CmBoardVoteItemRepository;
import com.bandi.backend.repository.CmBoardVoteJoinRepository;
import com.bandi.backend.repository.CmBoardVoteRepository;
import com.bandi.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 게시글 투표 서비스
 * - 투표는 게시글 작성 시 함께 생성 (투표 사용 게시판만)
 * - 참여 후 변경·취소 불가
 * - 결과 공개: 참여했거나 종료된 경우에만 항목별 득표 공개, 그 외에는 참여 인원만
 */
@Service
@RequiredArgsConstructor
public class BoardVoteService {

    private static final String STAT_ACTIVE = "A";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter YMDHMS =
            DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT);
    private static final int TITLE_MAX = 200;
    private static final int ITEM_MAX_LEN = 200;
    private static final int ITEM_MIN_CNT = 2;
    private static final int ITEM_MAX_CNT = 10;
    private static final long END_MIN_MINUTES = 55;      // 화면 최소 1시간 (전송 지연 여유 5분)
    private static final long END_MAX_DAYS = 30;

    private final CmBoardVoteRepository voteRepository;
    private final CmBoardVoteItemRepository voteItemRepository;
    private final CmBoardVoteJoinRepository voteJoinRepository;
    private final BoardRepository boardRepository;
    private final UserRepository userRepository;

    /** 검증을 마친 투표 생성 정보 */
    public record ValidatedVote(String title, String multiSelYn, String anonYn, String endDtime, List<String> items) {}

    /**
     * 투표 입력값 검증 (게시글 저장 전에 호출)
     * @return 투표가 없으면 null
     */
    public ValidatedVote validate(BoardVoteCreateDto req, CmBoardType boardType) {
        if (req == null) {
            return null;
        }
        if (!"Y".equals(boardType.getVoteUseYn())) {
            throw new IllegalArgumentException("이 게시판은 투표 기능을 사용하지 않습니다.");
        }

        String title = req.getVoteTitle() == null ? "" : req.getVoteTitle().trim();
        if (title.isEmpty()) {
            throw new IllegalArgumentException("투표 제목을 입력해 주세요.");
        }
        if (title.length() > TITLE_MAX) {
            throw new IllegalArgumentException("투표 제목은 " + TITLE_MAX + "자 이내로 입력해 주세요.");
        }

        List<String> items = req.getItems() == null ? List.of() : req.getItems().stream()
                .map(s -> s == null ? "" : s.trim())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        if (items.size() < ITEM_MIN_CNT || items.size() > ITEM_MAX_CNT) {
            throw new IllegalArgumentException("투표 항목은 " + ITEM_MIN_CNT + "~" + ITEM_MAX_CNT + "개로 입력해 주세요.");
        }
        if (items.stream().anyMatch(s -> s.length() > ITEM_MAX_LEN)) {
            throw new IllegalArgumentException("투표 항목은 " + ITEM_MAX_LEN + "자 이내로 입력해 주세요.");
        }
        if (new HashSet<>(items.stream().map(String::toLowerCase).toList()).size() != items.size()) {
            throw new IllegalArgumentException("같은 투표 항목이 있습니다.");
        }

        String multiSelYn = ynOrDefault(req.getMultiSelYn(), "N", "복수 선택");
        String anonYn = ynOrDefault(req.getAnonYn(), "Y", "익명 투표");

        LocalDateTime end = parseEnd(req.getVoteEndDtime());
        LocalDateTime now = LocalDateTime.now(KST);
        if (end.isBefore(now.plusMinutes(END_MIN_MINUTES))) {
            throw new IllegalArgumentException("투표 종료 일시는 지금부터 1시간 이후로 설정해 주세요.");
        }
        if (end.isAfter(now.plusDays(END_MAX_DAYS))) {
            throw new IllegalArgumentException("투표 기간은 최대 " + END_MAX_DAYS + "일까지 설정할 수 있습니다.");
        }

        return new ValidatedVote(title, multiSelYn, anonYn, end.format(YMDHMS), items);
    }

    /** 투표 저장 (게시글 저장과 같은 트랜잭션에서 호출) */
    @Transactional
    public void create(Long boardNo, ValidatedVote v, String userId, String now) {
        CmBoardVote vote = new CmBoardVote();
        vote.setBoardNo(boardNo);
        vote.setVoteTitle(v.title());
        vote.setMultiSelYn(v.multiSelYn());
        vote.setAnonYn(v.anonYn());
        vote.setVoteEndDtime(v.endDtime());
        vote.setVoteStatCd(STAT_ACTIVE);
        vote.setInsDtime(now);
        vote.setInsId(userId);
        vote.setUpdDtime(now);
        vote.setUpdId(userId);
        CmBoardVote saved = voteRepository.save(vote);

        List<CmBoardVoteItem> items = new ArrayList<>();
        for (int i = 0; i < v.items().size(); i++) {
            CmBoardVoteItem item = new CmBoardVoteItem();
            item.setVoteNo(saved.getVoteNo());
            item.setItemSeq(i + 1);
            item.setItemNm(v.items().get(i));
            item.setVoteCnt(0);
            item.setInsDtime(now);
            item.setInsId(userId);
            item.setUpdDtime(now);
            item.setUpdId(userId);
            items.add(item);
        }
        voteItemRepository.saveAll(items);
    }

    /** 게시글의 투표 조회 (없으면 null) */
    @Transactional(readOnly = true)
    public BoardVoteDto getVote(Long boardNo, String userId) {
        return voteRepository.findByBoardNo(boardNo)
                .map(vote -> toDto(vote, userId))
                .orElse(null);
    }

    /** 투표 참여 (변경·취소 불가) */
    @Transactional
    public BoardVoteDto join(Long boardNo, String userId, List<Long> voteItemNos) {
        String uid = userId == null ? "" : userId.trim();
        if (uid.isEmpty() || !userRepository.existsById(uid)) {
            throw new SecurityException("로그인이 필요한 서비스입니다.");
        }

        Board board = boardRepository.findById(boardNo)
                .filter(b -> STAT_ACTIVE.equals(b.getBoardStatCd()))
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다."));

        // 같은 투표에 대한 동시 참여 요청을 순서대로 처리 (중복 참여·단일 선택 위반 방지)
        CmBoardVote vote = voteRepository.findByBoardNoForUpdate(board.getBoardNo())
                .orElseThrow(() -> new IllegalArgumentException("투표를 찾을 수 없습니다."));

        if (isEnded(vote)) {
            throw new IllegalArgumentException("종료된 투표입니다.");
        }
        if (voteJoinRepository.existsByVoteNoAndUserId(vote.getVoteNo(), uid)) {
            throw new IllegalStateException("이미 참여한 투표입니다. 투표는 변경할 수 없습니다.");
        }

        List<Long> selected = voteItemNos == null ? List.of()
                : voteItemNos.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("투표할 항목을 선택해 주세요.");
        }
        if (!"Y".equals(vote.getMultiSelYn()) && selected.size() > 1) {
            throw new IllegalArgumentException("한 개의 항목만 선택할 수 있습니다.");
        }

        Set<Long> validItemNos = voteItemRepository.findByVoteNoOrderByItemSeqAsc(vote.getVoteNo()).stream()
                .map(CmBoardVoteItem::getVoteItemNo)
                .collect(Collectors.toSet());
        if (!validItemNos.containsAll(selected)) {
            throw new IllegalArgumentException("투표 항목이 올바르지 않습니다.");
        }

        String now = LocalDateTime.now(KST).format(YMDHMS);
        List<CmBoardVoteJoin> joins = new ArrayList<>();
        for (Long itemNo : selected) {
            CmBoardVoteJoin join = new CmBoardVoteJoin();
            join.setVoteNo(vote.getVoteNo());
            join.setVoteItemNo(itemNo);
            join.setUserId(uid);
            join.setInsDtime(now);
            join.setInsId(uid);
            join.setUpdDtime(now);
            join.setUpdId(uid);
            joins.add(join);
            voteItemRepository.increaseVoteCnt(vote.getVoteNo(), itemNo, now, uid);
        }
        voteJoinRepository.saveAll(joins);
        voteJoinRepository.flush();

        return toDto(vote, uid);
    }

    // ---------------------------------------------------------------------

    private BoardVoteDto toDto(CmBoardVote vote, String userId) {
        boolean ended = isEnded(vote);
        List<CmBoardVoteJoin> myJoins = (userId == null || userId.isBlank())
                ? List.of() : voteJoinRepository.findByVoteNoAndUserId(vote.getVoteNo(), userId);
        boolean participated = !myJoins.isEmpty();
        boolean resultVisible = participated || ended;

        List<CmBoardVoteItem> items = voteItemRepository.findByVoteNoOrderByItemSeqAsc(vote.getVoteNo());

        // 공개 투표이고 결과 공개 상태면 항목별 참여자 닉네임
        Map<Long, List<String>> votersByItem = Collections.emptyMap();
        if (resultVisible && "N".equals(vote.getAnonYn())) {
            List<CmBoardVoteJoin> allJoins = voteJoinRepository.findByVoteNo(vote.getVoteNo());
            List<String> userIds = allJoins.stream().map(CmBoardVoteJoin::getUserId).distinct().toList();
            Map<String, String> nickMap = userIds.isEmpty() ? Map.of()
                    : userRepository.findByUserIdIn(userIds).stream()
                    .collect(Collectors.toMap(User::getUserId,
                            u -> u.getUserNickNm() != null ? u.getUserNickNm() : "사용자", (a, b) -> a));
            votersByItem = allJoins.stream().collect(Collectors.groupingBy(
                    CmBoardVoteJoin::getVoteItemNo,
                    Collectors.mapping(j -> nickMap.getOrDefault(j.getUserId(), "사용자"), Collectors.toList())));
        }

        final Map<Long, List<String>> voters = votersByItem;
        List<BoardVoteDto.Item> itemDtos = items.stream()
                .map(i -> BoardVoteDto.Item.builder()
                        .voteItemNo(i.getVoteItemNo())
                        .itemSeq(i.getItemSeq())
                        .itemNm(i.getItemNm())
                        .voteCnt(resultVisible ? i.getVoteCnt() : null)
                        .voterNickNms(resultVisible && "N".equals(vote.getAnonYn())
                                ? voters.getOrDefault(i.getVoteItemNo(), List.of()) : null)
                        .build())
                .collect(Collectors.toList());

        return BoardVoteDto.builder()
                .voteNo(vote.getVoteNo())
                .boardNo(vote.getBoardNo())
                .voteTitle(vote.getVoteTitle())
                .multiSelYn(vote.getMultiSelYn())
                .anonYn(vote.getAnonYn())
                .voteEndDtime(vote.getVoteEndDtime())
                .ended(ended)
                .participated(participated)
                .resultVisible(resultVisible)
                .totalVoters(voteJoinRepository.countDistinctUsers(vote.getVoteNo()))
                .myItemNos(myJoins.stream().map(CmBoardVoteJoin::getVoteItemNo).toList())
                .items(itemDtos)
                .build();
    }

    /** 종료 여부: 상태가 정상이 아니거나 종료 일시가 지난 경우 */
    private boolean isEnded(CmBoardVote vote) {
        if (!STAT_ACTIVE.equals(vote.getVoteStatCd())) {
            return true;
        }
        String end = vote.getVoteEndDtime();
        if (end == null || end.isBlank()) {
            return false;
        }
        String now = LocalDateTime.now(KST).format(YMDHMS);
        return now.compareTo(end) >= 0;
    }

    /** YYYYMMDDHHMM 또는 YYYYMMDDHHMMSS (구분자 허용) → LocalDateTime */
    private LocalDateTime parseEnd(String value) {
        String digits = value == null ? "" : value.replaceAll("[^0-9]", "");
        if (digits.length() == 12) {
            digits = digits + "00";
        }
        if (digits.length() != 14) {
            throw new IllegalArgumentException("투표 종료 일시를 입력해 주세요.");
        }
        try {
            return LocalDateTime.parse(digits, YMDHMS);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("투표 종료 일시 형식이 올바르지 않습니다.");
        }
    }

    private String ynOrDefault(String value, String def, String label) {
        String v = value == null || value.isBlank() ? def : value.trim().toUpperCase();
        if (!"Y".equals(v) && !"N".equals(v)) {
            throw new IllegalArgumentException(label + " 값이 올바르지 않습니다.");
        }
        return v;
    }
}
