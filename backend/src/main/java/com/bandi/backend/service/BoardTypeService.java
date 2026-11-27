package com.bandi.backend.service;

import com.bandi.backend.dto.BoardTypeCreateDto;
import com.bandi.backend.dto.BoardTypeDto;
import com.bandi.backend.entity.common.CmBoardType;
import com.bandi.backend.repository.CmBoardTypeRepository;
import com.bandi.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 게시판 유형(사용자 개설 게시판) 서비스
 * - 인기 순위: 최근 1개월 게시글 + 댓글 수 기준
 * - 순위 집계는 게시글/댓글이 많을수록 무거우므로 10분간 메모리 캐시
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BoardTypeService {

    public static final String STAT_ACTIVE = "A";
    public static final String SORT_POPULAR = "POPULAR";
    public static final String SORT_NEWEST = "NEWEST";
    public static final String SORT_MINE = "MINE";
    public static final String CATG_OFFICIAL = "OFFICIAL";
    public static final String CATG_USER = "USER";

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter YMDHMS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final long ACTIVITY_CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final int NAME_MIN = 2;
    private static final int NAME_MAX = 50;
    private static final int DESC_MAX = 200;

    private final CmBoardTypeRepository cmBoardTypeRepository;
    private final UserRepository userRepository;

    // 게시판 유형별 최근 1개월 활동 수 캐시
    private volatile Map<Long, Long> activityCache = Collections.emptyMap();
    private volatile long activityCachedAt = 0L;

    /** 메인 화면 TOP N (메인 노출 게시판만, 인기순) */
    @Transactional(readOnly = true)
    public List<BoardTypeDto> getTopBoardTypes(int size) {
        int limit = Math.max(1, Math.min(size, 20));
        return rankPopular(cmBoardTypeRepository.findByBoardTypeStatCd(STAT_ACTIVE)).stream()
                .filter(dto -> "Y".equals(dto.getMainDispYn()))
                .limit(limit)
                .collect(Collectors.toList());
    }

    /** 게시판 목록 (검색 + 정렬: POPULAR / NEWEST / MINE) */
    @Transactional(readOnly = true)
    public List<BoardTypeDto> getBoardTypes(String keyword, String sort, String userId) {
        List<BoardTypeDto> ranked = rankPopular(cmBoardTypeRepository.findByBoardTypeStatCd(STAT_ACTIVE));

        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        String sortKey = sort == null ? SORT_POPULAR : sort.trim().toUpperCase();

        List<BoardTypeDto> result = ranked.stream()
                .filter(dto -> kw.isEmpty()
                        || dto.getBoardTypeNm().toLowerCase().contains(kw)
                        || (dto.getBoardTypeDesc() != null && dto.getBoardTypeDesc().toLowerCase().contains(kw)))
                .filter(dto -> !SORT_MINE.equals(sortKey)
                        || (userId != null && !userId.isBlank() && userId.equals(dto.getCreateUserId())))
                .collect(Collectors.toList());

        if (SORT_NEWEST.equals(sortKey) || SORT_MINE.equals(sortKey)) {
            result.sort(Comparator.comparing(BoardTypeDto::getBoardTypeNo).reversed());
        }
        return result;
    }

    /** 게시판 상세 (개설자 닉네임 포함) */
    @Transactional(readOnly = true)
    public BoardTypeDto getBoardType(Long boardTypeNo) {
        CmBoardType type = cmBoardTypeRepository.findById(boardTypeNo)
                .filter(t -> STAT_ACTIVE.equals(t.getBoardTypeStatCd()))
                .orElseThrow(() -> new IllegalArgumentException("게시판을 찾을 수 없습니다."));

        // 유저 개설 게시판만 개설자 닉네임 표시 (공식 게시판은 표시하지 않음)
        String ownerNickNm = CATG_USER.equals(type.getBoardCatgCd()) && type.getCreateUserId() != null
                ? userRepository.findById(type.getCreateUserId()).map(u -> u.getUserNickNm()).orElse(null)
                : null;

        BoardTypeDto dto = toDto(type, null);
        dto.setOwnerNickNm(ownerNickNm);
        return dto;
    }

    /** 게시판 이름 사용 가능 여부 */
    @Transactional(readOnly = true)
    public boolean isNameAvailable(String name) {
        String normalized = normalizeName(name);
        if (normalized.length() < NAME_MIN || normalized.length() > NAME_MAX) {
            return false;
        }
        return !existsSimilarName(normalized);
    }

    /** 게시판 개설 */
    @Transactional
    public BoardTypeDto createBoardType(BoardTypeCreateDto req) {
        String userId = req.getUserId() == null ? "" : req.getUserId().trim();
        if (userId.isEmpty() || !userRepository.existsById(userId)) {
            throw new SecurityException("로그인 정보가 없습니다.");
        }

        String name = normalizeName(req.getBoardTypeNm());
        if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
            throw new IllegalArgumentException("게시판 이름은 " + NAME_MIN + "~" + NAME_MAX + "자로 입력해 주세요.");
        }
        if (existsSimilarName(name)) {
            throw new IllegalStateException("같거나 비슷한 이름의 게시판이 이미 있습니다.");
        }

        String desc = req.getBoardTypeDesc() == null ? null : req.getBoardTypeDesc().trim();
        if (desc != null && desc.isEmpty()) {
            desc = null;
        }
        if (desc != null && desc.length() > DESC_MAX) {
            throw new IllegalArgumentException("게시판 설명은 " + DESC_MAX + "자 이내로 입력해 주세요.");
        }

        String voteUseYn = req.getVoteUseYn() == null || req.getVoteUseYn().isBlank()
                ? "Y" : req.getVoteUseYn().trim().toUpperCase();
        if (!"Y".equals(voteUseYn) && !"N".equals(voteUseYn)) {
            throw new IllegalArgumentException("투표 기능 사용 여부 값이 올바르지 않습니다.");
        }

        String now = LocalDateTime.now(KST).format(YMDHMS);
        CmBoardType type = new CmBoardType();
        type.setBoardTypeNm(name);
        type.setBoardTypeDesc(desc);
        type.setSortSeq(1);
        type.setMainDispYn("Y");
        type.setVoteUseYn(voteUseYn);
        type.setBoardTypeStatCd(STAT_ACTIVE);
        // 현재는 공식 게시판 개설 기능이 없으므로 모두 유저 개설 게시판으로 등록 (개설자 ID 필수)
        type.setCreateUserId(userId);
        type.setBoardCatgCd(CATG_USER);
        type.setSubsCnt(0);
        type.setInsDtime(now);
        type.setInsId(userId);
        type.setUpdDtime(now);
        type.setUpdId(userId);

        return toDto(cmBoardTypeRepository.save(type), null);
    }

    /** 게시글 작성 시 사용 가능한 게시판인지 확인 */
    @Transactional(readOnly = true)
    public CmBoardType getActiveBoardTypeOrThrow(Long boardTypeNo) {
        if (boardTypeNo == null) {
            throw new IllegalArgumentException("게시판을 선택해 주세요.");
        }
        return cmBoardTypeRepository.findById(boardTypeNo)
                .filter(t -> STAT_ACTIVE.equals(t.getBoardTypeStatCd()))
                .orElseThrow(() -> new IllegalArgumentException("게시판을 찾을 수 없습니다."));
    }

    // ---------------------------------------------------------------------

    /** 인기순 정렬 + 전체 순위 부여 (활동 수 ↓, 정렬순서 ↑, 번호 ↑) */
    private List<BoardTypeDto> rankPopular(List<CmBoardType> types) {
        Map<Long, Long> activity = getActivityCounts();
        List<CmBoardType> sorted = new ArrayList<>(types);
        sorted.sort(Comparator
                .comparing((CmBoardType t) -> activity.getOrDefault(t.getBoardTypeNo(), 0L)).reversed()
                .thenComparing(t -> t.getSortSeq() == null ? Integer.MAX_VALUE : t.getSortSeq())
                .thenComparing(CmBoardType::getBoardTypeNo));

        List<BoardTypeDto> result = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            result.add(toDto(sorted.get(i), i + 1));
        }
        return result;
    }

    /** 최근 1개월 활동 수 (10분 캐시) */
    private Map<Long, Long> getActivityCounts() {
        long nowMs = System.currentTimeMillis();
        if (nowMs - activityCachedAt < ACTIVITY_CACHE_TTL_MS) {
            return activityCache;
        }
        synchronized (this) {
            if (nowMs - activityCachedAt < ACTIVITY_CACHE_TTL_MS) {
                return activityCache;
            }
            try {
                String since = LocalDateTime.now(KST).minusMonths(1).format(YMDHMS);
                Map<Long, Long> counts = new HashMap<>();
                for (Object[] row : cmBoardTypeRepository.countRecentActivityByBoardType(since)) {
                    if (row[0] != null) {
                        counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
                    }
                }
                activityCache = Collections.unmodifiableMap(counts);
                activityCachedAt = System.currentTimeMillis();
            } catch (Exception e) {
                // 집계 실패 시 기존 캐시 유지 (화면은 정렬순서 기준으로 노출)
                log.error("게시판 활동 수 집계 실패", e);
            }
            return activityCache;
        }
    }

    /** 공백 정리 (앞뒤 제거, 연속 공백 1칸) */
    private String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ");
    }

    /** 대소문자·공백을 무시하고 같은 이름이 있는지 (상태 무관) */
    private boolean existsSimilarName(String name) {
        String key = name.replaceAll("\\s+", "").toLowerCase();
        return cmBoardTypeRepository.findAll().stream()
                .map(t -> t.getBoardTypeNm() == null ? "" : t.getBoardTypeNm().replaceAll("\\s+", "").toLowerCase())
                .anyMatch(key::equals);
    }

    private BoardTypeDto toDto(CmBoardType t, Integer rank) {
        return BoardTypeDto.builder()
                .boardTypeNo(t.getBoardTypeNo())
                .boardTypeNm(t.getBoardTypeNm())
                .boardTypeDesc(t.getBoardTypeDesc())
                .voteUseYn(t.getVoteUseYn())
                .mainDispYn(t.getMainDispYn())
                .popularRank(rank)
                .insId(t.getInsId())
                .createUserId(t.getCreateUserId())
                .boardCatgCd(t.getBoardCatgCd())
                .subsCnt(t.getSubsCnt())
                .insDtime(t.getInsDtime())
                .build();
    }
}
