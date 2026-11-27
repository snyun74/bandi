package com.bandi.backend.service;

import com.bandi.backend.dto.BandCreateRequestDto;
import com.bandi.backend.entity.band.BnGroup;
import com.bandi.backend.entity.band.BnSession;
import com.bandi.backend.entity.band.BnUser;
import com.bandi.backend.repository.BnGroupRepository;
import com.bandi.backend.repository.BnSessionRepository;
import com.bandi.backend.repository.BnUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import com.bandi.backend.dto.BandDetailDto;

@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class BandService {

    private final BnGroupRepository bnGroupRepository;
    private final BnUserRepository bnUserRepository;
    private final BnSessionRepository bnSessionRepository;
    private final com.bandi.backend.repository.BnRsvSessionRepository bnRsvSessionRepository;
    private final com.bandi.backend.repository.ClanUserRepository clanUserRepository;
    private final com.bandi.backend.repository.CmAttachmentRepository cmAttachmentRepository;
    private final com.bandi.backend.repository.BandChatRoomRepository bandChatRoomRepository;
    private final ChatService chatService;
    private final com.bandi.backend.repository.BnReservationRepository bnReservationRepository;
    private final com.bandi.backend.repository.BnStudioRepository bnStudioRepository;
    private final com.bandi.backend.repository.BnRoomRepository bnRoomRepository;
    private final com.bandi.backend.repository.BandScheduleRepository bandScheduleRepository;
    private final com.bandi.backend.repository.UserRepository userRepository;
    private final UnionService unionService;

    @Transactional
    public Long createBand(BandCreateRequestDto dto) {
        String userId = dto.getUserId();
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String currentDate = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        // 0. 연합 합주방: 연합 채팅방 참여자만 생성 가능, 소속 밴드는 생성자의 연합 채팅방 소속 밴드로 고정
        com.bandi.backend.entity.clan.CnUnion union = null;
        if (dto.getUnionNo() != null) {
            union = unionService.requireJamCreatable(dto.getUnionNo(), userId);
            dto.setClanId(unionService.chatCnNo(union, userId));
        }

        // 1. Save BN_GROUP
        BnGroup group = new BnGroup();
        group.setBnType(dto.getClanId() != null ? "CLAN" : "NORL");
        group.setCnNo(dto.getClanId());
        if (union != null) {
            group.setUnionNo(union.getUnionNo());
            group.setGrpChatNo(union.getGrpChatNo());
        }
        group.setBnNm(dto.getTitle());
        group.setBnSongNm(dto.getSongTitle());
        group.setBnSingerNm(dto.getArtist());
        group.setBnPasswdFg(dto.isSecret() ? "Y" : "N");
        if (dto.isSecret()) {
            group.setBnPasswd(dto.getPassword());
        }
        group.setBnDesc(dto.getDescription());
        group.setBnLeaderId(userId);
        group.setBnConfFg("N"); // Default N
        group.setBnStatCd("A");
        if (dto.getAttachNo() != null) {
            group.setAttachNo(dto.getAttachNo());
        }
        group.setInsDtime(currentDateTime);
        group.setInsId(userId);
        group.setUpdDtime(currentDateTime);
        group.setUpdId(userId);

        BnGroup savedGroup = bnGroupRepository.save(group);
        Long bnNo = savedGroup.getBnNo();

        // 2. Save BN_USER (Leader) - Only for Normal (Free) Jams
        if (dto.getClanId() == null) {
            BnUser user = new BnUser();
            user.setBnNo(bnNo);
            user.setBnUserId(userId);
            user.setBnRoleCd("LEAD");
            user.setBnJoinDate(currentDate);
            user.setBnUserStatCd("A");
            user.setInsDtime(currentDateTime);
            user.setInsId(userId);
            user.setUpdDtime(currentDateTime);
            user.setUpdId(userId);

            bnUserRepository.save(user);
        }

        // 3. Save BN_SESSION (Basic + Custom)
        if (dto.getSessions() != null) {
            for (String sessionCode : dto.getSessions()) {
                BnSession session = new BnSession();
                session.setBnNo(bnNo);
                session.setBnSessionTypeCd(sessionCode);
                // bnSessionJoinUserId is default NULL
                session.setInsDtime(currentDateTime);
                session.setInsId(userId);
                session.setUpdDtime(currentDateTime);
                session.setUpdId(userId);

                bnSessionRepository.save(session);
            }
        }

        // 4. Create Chat Room
        com.bandi.backend.entity.band.BandChatRoom chatRoom = new com.bandi.backend.entity.band.BandChatRoom();
        chatRoom.setBnNo(bnNo);
        chatRoom.setBnRoomNm(dto.getTitle());
        chatRoom.setInsDtime(currentDateTime);
        chatRoom.setInsId(userId);
        chatRoom.setUpdDtime(currentDateTime);
        chatRoom.setUpdId(userId);

        bandChatRoomRepository.save(chatRoom);

        // 5. 연합 합주방이면 연합 채팅방에 생성 알림
        if (union != null) {
            unionService.announceJamCreated(union, userId, dto.getTitle());
        }

        return bnNo;
    }

    @Transactional(readOnly = true)
    public java.util.List<com.bandi.backend.dto.ClanJamListDto> getClanBandList(Long clanId, String userId,
            String keyword, String sort, String filterPart) {
        log.info("Fetching band list for clanId: {}, userId: {}, keyword: {}, sort: {}, filterPart: {}", clanId, userId,
                keyword, sort, filterPart);

        // Normalize keyword: remove spaces and convert to uppercase
        String normalizedKeyword = null;
        if (keyword != null && !keyword.isEmpty()) {
            normalizedKeyword = keyword.replaceAll("\\s+", "").toUpperCase();
        }

        // Fetch filtered bands from DB
        java.util.List<BnGroup> groups = bnGroupRepository.findFilteredBands(clanId, normalizedKeyword);

        log.info("Filtered groups count: {}", groups.size());

        java.util.List<com.bandi.backend.dto.ClanJamListDto> result = new java.util.ArrayList<>();
        java.util.Map<String, Integer> sessionOrderMap = getSessionOrderMap();

        for (BnGroup group : groups) {
            java.util.List<BnSession> sessions = bnSessionRepository.findAll().stream()
                    .filter(s -> s.getBnNo().equals(group.getBnNo()))
                    .collect(java.util.stream.Collectors.toList());

            java.util.List<com.bandi.backend.dto.ClanJamListDto.JamRoleDto> roleDtos = new java.util.ArrayList<>();
            boolean isFull = true;
            boolean isMember = group.getBnLeaderId().equals(userId);

            for (BnSession session : sessions) {
                String[] sessionInfo = getSessionInfo(session.getBnSessionTypeCd());
                String sessionName = sessionInfo[0];
                String offImg = sessionInfo[1];
                String onImg1 = sessionInfo[2];
                String onImg2 = sessionInfo[3];
                String userNick = null;
                String status = "empty";
                boolean isCurrentUser = false;

                if (session.getBnSessionJoinUserId() != null) {
                    userNick = getUserNickname(session.getBnSessionJoinUserId());
                    status = "occupied";
                    if (session.getBnSessionJoinUserId().equals(userId)) {
                        isCurrentUser = true;
                        isMember = true;
                    }
                } else {
                    isFull = false;
                }

                java.util.List<com.bandi.backend.entity.band.BnRsvSession> reservations = bnRsvSessionRepository
                        .findByBnNoAndBnSessionTypeCdOrderByBnRsvSessionNoAsc(
                                group.getBnNo(), session.getBnSessionTypeCd());

                java.util.List<String> reservedUserNicks = reservations.stream()
                        .map(rsv -> getUserNickname(rsv.getBnSessionRsvUserId()))
                        .collect(java.util.stream.Collectors.toList());

                boolean isCurrentUserReserved = reservations.stream()
                        .anyMatch(rsv -> userId != null && userId.equals(rsv.getBnSessionRsvUserId()));

                roleDtos.add(com.bandi.backend.dto.ClanJamListDto.JamRoleDto.builder()
                        .sessionNo(session.getBnSessionNo())
                        .sessionTypeCd(session.getBnSessionTypeCd())
                        .part(sessionName)
                        .user(userNick)
                        .status(status)
                        .isCurrentUser(isCurrentUser)
                        .isCurrentUserReserved(isCurrentUserReserved)
                        .reservedCount(reservations.size())
                        .reservedUsers(reservedUserNicks)
                        .offImgUrl(offImg)
                        .onImgUrl1(onImg1)
                        .onImgUrl2(onImg2)
                        .build());
            }

            // Sort roles: 1. comm_order (via map), 2. comm_detail_cd
            roleDtos.sort(java.util.Comparator.comparingInt(
                    (com.bandi.backend.dto.ClanJamListDto.JamRoleDto role) -> sessionOrderMap.getOrDefault(
                            role.getSessionTypeCd(), 999))
                    .thenComparing(com.bandi.backend.dto.ClanJamListDto.JamRoleDto::getSessionTypeCd));

            String attachFilePath = null;
            if (group.getAttachNo() != null) {
                attachFilePath = cmAttachmentRepository.findById(group.getAttachNo())
                        .map(com.bandi.backend.entity.common.CmAttachment::getFilePath)
                        .orElse(null);
            }

            result.add(com.bandi.backend.dto.ClanJamListDto.builder()
                    .id(group.getBnNo())
                    .title(group.getBnNm())
                    .songTitle(group.getBnSongNm())
                    .artist(group.getBnSingerNm())
                    .description(group.getBnDesc())
                    .attachFilePath(attachFilePath)
                    .isSecret("Y".equals(group.getBnPasswdFg()))
                    .isMember(isMember)
                    .isConfirmed("Y".equals(group.getBnConfFg()))
                    .status(group.getBnConfFg())
                    .roles(roleDtos)
                    .isFull(isFull)
                    .unionNo(group.getUnionNo())
                    .build());
        }

        // Apply Filter (Part)
        if (filterPart != null && !filterPart.isEmpty()) {
            result = result.stream()
                    .filter(dto -> dto.getRoles().stream()
                            .anyMatch(role -> role.getSessionTypeCd().equals(filterPart)
                                    && "empty".equals(role.getStatus())))
                    .collect(java.util.stream.Collectors.toList());
        }

        // Apply Sort
        if ("emptyAsc".equals(sort)) {
            result.sort(java.util.Comparator.comparingLong(dto -> dto.getRoles().stream()
                    .filter(r -> "empty".equals(r.getStatus())).count()));
        } else if ("emptyDesc".equals(sort)) {
            result.sort((a, b) -> Long.compare(
                    b.getRoles().stream().filter(r -> "empty".equals(r.getStatus())).count(),
                    a.getRoles().stream().filter(r -> "empty".equals(r.getStatus())).count()));
        } else {
            // "latest" or default
            result.sort((a, b) -> Long.compare(b.getId(), a.getId()));
        }

        return result;
    }

    @Transactional
    public void joinBand(com.bandi.backend.dto.BandJoinDto dto) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String currentDate = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        BnGroup group = bnGroupRepository.findById(dto.getBnNo())
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        if ("Y".equals(group.getBnConfFg())) {
            throw new RuntimeException("확정된 합주는 변경할 수 없습니다.");
        }

        // 연합 합주방: 연합 채팅방 참여자만 참여 가능 (일반 합주방은 기존 조건 그대로)
        if (group.getUnionNo() != null) {
            unionService.requireUnionJamParticipant(group.getUnionNo(), dto.getUserId());
        }

        // 0. Check for duplicate join - REMOVED to allow multi-session
        // boolean alreadyJoined = bnSessionRepository.findAll().stream()
        // .anyMatch(s -> s.getBnNo().equals(dto.getBnNo()) &&
        // dto.getUserId().equals(s.getBnSessionJoinUserId()));

        // if (alreadyJoined) {
        // throw new RuntimeException("이미 이 합주에 참여 중입니다.");
        // }

        // 1. Check and Update BN_SESSION first (Strict concurrency check)
        BnSession session = null;
        if (dto.getSessionNo() != null) {
            session = bnSessionRepository.findById(dto.getSessionNo()).orElse(null);
        } else {
            // Fallback if sessionNo not provided (search by Type + BnNo)
            java.util.List<BnSession> sessions = bnSessionRepository.findAll();
            for (BnSession s : sessions) {
                if (s.getBnNo().equals(dto.getBnNo()) && s.getBnSessionTypeCd().equals(dto.getSessionTypeCd())) {
                    session = s;
                    break;
                }
            }
        }

        if (session == null) {
            throw new RuntimeException("세션 정보를 찾을 수 없습니다.");
        }

        // Concurrency Check: Verify if session is already taken by another user
        if (session.getBnSessionJoinUserId() != null && !session.getBnSessionJoinUserId().isEmpty()) {
            if (dto.getUserId().equals(session.getBnSessionJoinUserId())) {
                throw new RuntimeException("이미 해당 세션에 참여 중입니다.");
            } else {
                throw new RuntimeException("이미 다른 사용자가 먼저 참여한 세션입니다. (새로고침 후 대기 예약을 이용해주세요)");
            }
        }

        session.setBnSessionJoinUserId(dto.getUserId());
        session.setUpdDtime(currentDateTime);
        session.setUpdId(dto.getUserId());
        bnSessionRepository.save(session);

        // 2. Insert BN_USER only if not already registered in this band
        com.bandi.backend.entity.band.BnUserId bnUserId = new com.bandi.backend.entity.band.BnUserId(dto.getBnNo(), dto.getUserId());
        if (!bnUserRepository.existsById(bnUserId)) {
            BnUser user = new BnUser();
            user.setBnNo(dto.getBnNo());
            user.setBnUserId(dto.getUserId());
            user.setBnRoleCd("NORL");
            user.setBnJoinDate(currentDate);
            user.setBnUserStatCd("A");
            user.setInsDtime(currentDateTime);
            user.setInsId(dto.getUserId());
            user.setUpdDtime(currentDateTime);
            user.setUpdId(dto.getUserId());
            bnUserRepository.save(user);
        }

        updateBandLeader(dto.getBnNo());
    }

    @Transactional
    public void cancelBand(com.bandi.backend.dto.BandJoinDto dto) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        BnGroup group = bnGroupRepository.findById(dto.getBnNo())
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        if ("Y".equals(group.getBnConfFg())) {
            throw new RuntimeException("확정된 합주는 변경할 수 없습니다.");
        }

        // 1. Update BN_SESSION (Cancel the specific session)
        BnSession session = null;
        if (dto.getSessionNo() != null) {
            session = bnSessionRepository.findById(dto.getSessionNo()).orElse(null);
        } else {
            java.util.List<BnSession> sessions = bnSessionRepository.findAll();
            for (BnSession s : sessions) {
                if (s.getBnNo().equals(dto.getBnNo()) && s.getBnSessionTypeCd().equals(dto.getSessionTypeCd())) {
                    session = s;
                    break;
                }
            }
        }

        if (session != null) {
            if (dto.getUserId().equals(session.getBnSessionJoinUserId())) {
                session.setBnSessionJoinUserId(null);
                session.setUpdDtime(currentDateTime);
                session.setUpdId(dto.getUserId());
                bnSessionRepository.save(session);

                // 예약자 자동 승격: 가장 낮은 순번(BN_RSV_SESSION_NO ASC) 예약자를 자동 참여
                java.util.List<com.bandi.backend.entity.band.BnRsvSession> reservations = bnRsvSessionRepository
                        .findByBnNoAndBnSessionTypeCdOrderByBnRsvSessionNoAsc(
                                dto.getBnNo(), session.getBnSessionTypeCd());

                if (!reservations.isEmpty()) {
                    com.bandi.backend.entity.band.BnRsvSession firstRsv = reservations.get(0);
                    String rsvUserId = firstRsv.getBnSessionRsvUserId();

                    // 세션에 예약자 참여 처리
                    session.setBnSessionJoinUserId(rsvUserId);
                    session.setUpdDtime(currentDateTime);
                    session.setUpdId(rsvUserId);
                    bnSessionRepository.save(session);

                    // BN_USER에 없으면 등록
                    com.bandi.backend.entity.band.BnUserId bnUserId = new com.bandi.backend.entity.band.BnUserId(
                            dto.getBnNo(), rsvUserId);
                    if (!bnUserRepository.existsById(bnUserId)) {
                        BnUser newUser = new BnUser();
                        newUser.setBnNo(dto.getBnNo());
                        newUser.setBnUserId(rsvUserId);
                        newUser.setBnRoleCd("NORL");
                        newUser.setBnJoinDate(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")));
                        newUser.setBnUserStatCd("A");
                        newUser.setInsDtime(currentDateTime);
                        newUser.setInsId(rsvUserId);
                        newUser.setUpdDtime(currentDateTime);
                        newUser.setUpdId(rsvUserId);
                        bnUserRepository.save(newUser);
                    }

                    // 예약 레코드 삭제
                    bnRsvSessionRepository.delete(firstRsv);
                }
            }
        }

        // 2. Check if user is still in ANY other session of this band
        boolean stillInStats = bnSessionRepository.findAll().stream()
                .anyMatch(s -> s.getBnNo().equals(dto.getBnNo()) &&
                        dto.getUserId().equals(s.getBnSessionJoinUserId()));

        // 3. Delete BN_USER only if NOT in any session
        if (!stillInStats) {
            com.bandi.backend.entity.band.BnUserId bnUserId = new com.bandi.backend.entity.band.BnUserId(dto.getBnNo(),
                    dto.getUserId());
            bnUserRepository.deleteById(bnUserId);
        }

        updateBandLeader(dto.getBnNo());
    }

    // Helper methods (Placeholder for actual DB calls or injected services)
    // We need to inject repositories for these or use EntityManager
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    // Quick helpers using EM to avoid circular dependencies or clutter
    private String[] getSessionInfo(String code) {
        if (code == null)
            return new String[] { "Unknown", null, null, null };
        try {
            String sql = "SELECT COMM_DETAIL_NM, REF_01_NM, REF_02_NM, REF_03_NM FROM CM_COMM_DETAIL WHERE COMM_CD = 'BD100' AND COMM_DETAIL_CD = :code";
            Object[] result = (Object[]) entityManager.createNativeQuery(sql)
                    .setParameter("code", code)
                    .getSingleResult();
            return new String[] {
                    (String) result[0],
                    (String) result[1],
                    (String) result[2],
                    (String) result[3]
            };
        } catch (Exception e) {
            log.error("Error getting session info for code: {}", code, e);
            return new String[] { code, null, null, null }; // Fallback
        }
    }

    private String getUserNickname(String userId) {
        if (userId == null)
            return null;
        try {
            String sql = "SELECT user_nick_nm FROM mm_user WHERE user_id = :userId";
            return (String) entityManager.createNativeQuery(sql)
                    .setParameter("userId", userId)
                    .getSingleResult();
        } catch (Exception e) {
            return "Unknown";
        }
    }

    @SuppressWarnings("unchecked")
    private java.util.Map<String, Integer> getSessionOrderMap() {
        try {
            String sql = "SELECT COMM_DETAIL_CD, COMM_ORDER FROM CM_COMM_DETAIL WHERE COMM_CD = 'BD100'";
            java.util.List<Object[]> results = entityManager.createNativeQuery(sql).getResultList();

            java.util.Map<String, Integer> orderMap = new java.util.HashMap<>();
            for (Object[] row : results) {
                String code = (String) row[0];
                Integer order = ((Number) row[1]).intValue();
                orderMap.put(code, order);
            }
            return orderMap;
        } catch (Exception e) {
            log.error("Error fetching session order map", e);
            return new java.util.HashMap<>();
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<com.bandi.backend.dto.ClanJamListDto> getRecentNonFullBands(Long clanId, int limit,
            String userId) {
        java.util.List<com.bandi.backend.dto.ClanJamListDto> allBands = getClanBandList(clanId, userId, null, "latest",
                null);

        return allBands.stream()
                .limit(limit)
                .collect(java.util.stream.Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BandDetailDto getBandDetail(Long bnNo, String userId) {
        // 1. (Check removed)

        // 2. Fetch Group Info
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // 3. Fetch Sessions
        java.util.List<BnSession> sessions = bnSessionRepository.findAll().stream()
                .filter(s -> s.getBnNo().equals(bnNo))
                .collect(java.util.stream.Collectors.toList());

        // Fetch BnUsers to identify roles (LEAD)
        java.util.List<BnUser> bandMembers = bnUserRepository.findByBnNo(bnNo);
        java.util.Map<String, String> userRoleMap = bandMembers.stream()
                .collect(java.util.stream.Collectors.toMap(BnUser::getBnUserId, BnUser::getBnRoleCd));

        java.util.Map<String, Integer> sessionOrderMap = getSessionOrderMap();
        java.util.List<com.bandi.backend.dto.ClanJamListDto.JamRoleDto> roleDtos = new java.util.ArrayList<>();

        for (BnSession session : sessions) {
            String[] sessionInfo = getSessionInfo(session.getBnSessionTypeCd());
            String sessionName = sessionInfo[0];
            String offImg = sessionInfo[1];
            String onImg1 = sessionInfo[2];
            String onImg2 = sessionInfo[3];
            String userNick = null;
            String status = "empty";
            boolean isCurrentUser = false;
            boolean isRoleBandLeader = false;

            if (session.getBnSessionJoinUserId() != null) {
                userNick = getUserNickname(session.getBnSessionJoinUserId());
                status = "occupied";
                if (session.getBnSessionJoinUserId().equals(userId)) {
                    isCurrentUser = true;
                }

                String roleCd = userRoleMap.get(session.getBnSessionJoinUserId());
                if ("LEAD".equals(roleCd)) {
                    isRoleBandLeader = true;
                }
            }

            int reservedCount = (int) bnRsvSessionRepository.countByBnNoAndBnSessionTypeCd(
                    bnNo, session.getBnSessionTypeCd());

            roleDtos.add(com.bandi.backend.dto.ClanJamListDto.JamRoleDto.builder()
                    .sessionNo(session.getBnSessionNo())
                    .sessionTypeCd(session.getBnSessionTypeCd())
                    .part(sessionName)
                    .user(userNick)
                    .status(status)
                    .isCurrentUser(isCurrentUser)
                    .isCurrentUser(isCurrentUser)
                    .isBandLeader(isRoleBandLeader)
                    .reservedCount(reservedCount)
                    .userId(session.getBnSessionJoinUserId())
                    .offImgUrl(offImg)
                    .onImgUrl1(onImg1)
                    .onImgUrl2(onImg2)
                    .build());
        }

        // Sort roles
        roleDtos.sort(java.util.Comparator.comparingInt(
                (com.bandi.backend.dto.ClanJamListDto.JamRoleDto role) -> sessionOrderMap.getOrDefault(
                        role.getSessionTypeCd(), 999))
                .thenComparing(com.bandi.backend.dto.ClanJamListDto.JamRoleDto::getSessionTypeCd));

        // 4. Calculate Permissions
        boolean isBandLeader = group.getBnLeaderId().equals(userId);
        boolean canManage = isBandLeader;

        if (!canManage && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            // Check Clan Role
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), userId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);

            if (clanUser != null) {
                String role = clanUser.getCnUserRoleCd();
                if ("01".equals(role) || "02".equals(role)) { // 01: Host, 02: Executive
                    canManage = true;
                }
            }
        }

        String imgUrl = null;
        if (group.getAttachNo() != null) {
            com.bandi.backend.entity.common.CmAttachment attachment = cmAttachmentRepository
                    .findById(group.getAttachNo()).orElse(null);
            if (attachment != null) {
                imgUrl = attachment.getFilePath();
            }
        }

        return BandDetailDto.builder()
                .id(group.getBnNo())
                .title(group.getBnNm())
                .songTitle(group.getBnSongNm())
                .artist(group.getBnSingerNm())
                .description(group.getBnDesc())
                .isSecret("Y".equals(group.getBnPasswdFg()))
                .isLeader(isBandLeader)
                .isConfirmed("Y".equals(group.getBnConfFg()))
                .canManage(canManage)
                .status(group.getBnConfFg())
                .imgUrl(imgUrl)
                .roles(roleDtos)
                .build();
    }

    @Transactional
    public void deleteBand(Long bnNo, String userId) {
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // Permission Check (Same logic as canManage usually, but minimal verification
        // here)
        // Ideally should reuse logic or check strictly. For now check Leader.
        // But for Clan Executives, we need to check again.
        boolean isBandLeader = group.getBnLeaderId().equals(userId);
        boolean hasPermission = isBandLeader;

        if (!hasPermission && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), userId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null) {
                String role = clanUser.getCnUserRoleCd();
                if ("01".equals(role) || "02".equals(role)) {
                    hasPermission = true;
                }
            }
        }

        if (!hasPermission) {
            throw new RuntimeException("삭제 권한이 없습니다.");
        }

        // Soft Delete or Hard Delete? Requirements said "Delete", usually soft delete
        // 'D' stat
        // But checking createBand, it sets 'A'. Let's set to 'D'.
        group.setBnStatCd("D");
        group.setBnConfFg("D");
        group.setUpdDtime(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
        group.setUpdId(userId);
        bnGroupRepository.save(group);
    }

    private final com.bandi.backend.repository.BnEvaluationResultRepository bnEvaluationResultRepository;
    private final com.bandi.backend.repository.BnEvaluationRepository bnEvaluationRepository;

    @Transactional(readOnly = true)
    public com.bandi.backend.dto.PendingEvaluationDto getPendingEvaluation(String userId) {
        // 1. Find ANY pending evaluation for this user
        // We can use the BnEvaluationRepository. But wait, it's a composite key entity.
        // We need a query method in repository to find by UserId and EvalYn='N'
        // Let's add that to repository first. Or use EntityManager here for quick
        // prototyping.
        // Given complexity, let's use EntityManager for the dynamic check.

        String sql = "SELECT BN_NO FROM BN_EVALUATION WHERE BN_EVAL_USER_ID = :userId AND BN_EVAL_YN = 'N' ORDER BY INS_DTIME ASC LIMIT 1";
        try {
            Long bnNo = (Long) entityManager.createNativeQuery(sql)
                    .setParameter("userId", userId)
                    .getSingleResult();

            if (bnNo != null) {
                // Fetch Band Info
                BnGroup group = bnGroupRepository.findById(bnNo).orElseThrow();

                // Fetch Targets (Participants of the session, excluding self)
                java.util.List<BnSession> sessions = bnSessionRepository.findAll().stream()
                        .filter(s -> s.getBnNo().equals(bnNo) && s.getBnSessionJoinUserId() != null
                                && !s.getBnSessionJoinUserId().equals(userId))
                        .collect(java.util.stream.Collectors.toList());

                java.util.List<com.bandi.backend.dto.PendingEvaluationDto.EvaluationTargetDto> targets = sessions
                        .stream()
                        .collect(java.util.stream.Collectors.toMap(
                                BnSession::getBnSessionJoinUserId,
                                s -> {
                                    String targetUserId = s.getBnSessionJoinUserId();
                                    String nick = getUserNickname(targetUserId);
                                    String part = getSessionInfo(s.getBnSessionTypeCd())[0];
                                    return new com.bandi.backend.dto.PendingEvaluationDto.EvaluationTargetDto(
                                            targetUserId, nick, part);
                                },
                                (existing, duplicate) -> existing // 중복 시 첫 번째 항목 유지
                        ))
                        .values()
                        .stream()
                        .collect(java.util.stream.Collectors.toList());

                return com.bandi.backend.dto.PendingEvaluationDto.builder()
                        .bnNo(bnNo)
                        .title(group.getBnNm())
                        .songTitle(group.getBnSongNm())
                        .artist(group.getBnSingerNm())
                        .targets(targets)
                        .build();
            }
        } catch (jakarta.persistence.NoResultException e) {
            return null; // No pending evaluation
        } catch (Exception e) {
            log.error("Error checking pending evaluation", e);
        }
        return null;
    }

    @Transactional
    public void createTestEvaluation(String userId) {
        Long bnNo = 1L; // Assuming ID 1 exists. If not, it might fail foreign key check if enforced.
        // Let's check for ANY band.
        java.util.List<BnGroup> groups = bnGroupRepository.findAll();
        if (!groups.isEmpty()) {
            bnNo = groups.get(0).getBnNo();
        }

        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        com.bandi.backend.entity.band.BnEvaluation eval = new com.bandi.backend.entity.band.BnEvaluation();
        eval.setBnNo(bnNo);
        eval.setBnEvalUserId(userId);
        eval.setBnEvalYn("N");
        eval.setInsDtime(currentDateTime);
        eval.setInsId(userId);
        eval.setUpdDtime(currentDateTime);
        eval.setUpdId(userId);

        bnEvaluationRepository.save(eval);
    }

    @Transactional
    public void submitEvaluation(com.bandi.backend.dto.EvaluationSubmissionDto dto) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String userId = dto.getUserId();
        Long bnNo = dto.getBnNo();

        // 1. Save Results
        for (com.bandi.backend.dto.EvaluationSubmissionDto.EvaluationResultDto result : dto.getResults()) {
            com.bandi.backend.entity.band.BnEvaluationResult entity = new com.bandi.backend.entity.band.BnEvaluationResult();
            entity.setBnNo(bnNo);
            entity.setBnEvalUserId(userId);
            entity.setBnSessionJoinUserId(result.getTargetUserId());
            entity.setBnEvalScore(result.getScore());
            entity.setBnMoodMakerFg(result.isMoodMaker() ? "Y" : "N");
            entity.setInsDtime(currentDateTime);
            entity.setInsId(userId);
            entity.setUpdDtime(currentDateTime);
            entity.setUpdId(userId);
            bnEvaluationResultRepository.save(entity);
        }

        // 2. Update Status in BN_EVALUATION
        com.bandi.backend.entity.band.BnEvaluationId id = new com.bandi.backend.entity.band.BnEvaluationId(bnNo,
                userId);
        com.bandi.backend.entity.band.BnEvaluation evaluation = bnEvaluationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("평가 기록을 찾을 수 없습니다."));
        evaluation.setBnEvalYn("Y");
        evaluation.setUpdDtime(currentDateTime);
        evaluation.setUpdId(userId);
        bnEvaluationRepository.save(evaluation);
    }

    @Transactional
    public void updateBandStatus(Long bnNo, String userId, String status) {
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // Permission Check
        boolean isBandLeader = group.getBnLeaderId().equals(userId);
        boolean hasPermission = isBandLeader;

        if (!hasPermission && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), userId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null) {
                String role = clanUser.getCnUserRoleCd();
                if ("01".equals(role) || "02".equals(role)) {
                    hasPermission = true;
                }
            }
        }

        if (!hasPermission) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }

        if ("Y".equals(status)) {
            boolean isFull = bnSessionRepository.findAll().stream()
                    .filter(s -> s.getBnNo().equals(bnNo))
                    .allMatch(s -> s.getBnSessionJoinUserId() != null);

            if (!isFull) {
                throw new RuntimeException("모든 세션이 참여되어야 확정할 수 있습니다.");
            }

            // 채팅방 생성 확인 및 초기 메시지 발송
            String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            if (!bandChatRoomRepository.existsById(bnNo)) {
                com.bandi.backend.entity.band.BandChatRoom chatRoom = new com.bandi.backend.entity.band.BandChatRoom();
                chatRoom.setBnNo(bnNo);
                chatRoom.setBnRoomNm(group.getBnNm());
                chatRoom.setInsDtime(currentDateTime);
                chatRoom.setInsId(userId);
                chatRoom.setUpdDtime(currentDateTime);
                chatRoom.setUpdId(userId);
                bandChatRoomRepository.save(chatRoom);
            }

            com.bandi.backend.dto.ChatMessageCreateDto chatDto = new com.bandi.backend.dto.ChatMessageCreateDto();
            chatDto.setCnNo(bnNo);
            chatDto.setSndUserId(userId);
            chatDto.setMsg("합주팀이 확정됐어요! 대화를 시작해보세요!");
            chatDto.setMsgTypeCd("TEXT");
            chatDto.setRoomType("BAND");
            chatService.saveMessage(chatDto);
        }

        // Handle End Jam Logic (Status 'E')
        if ("E".equals(status)) {
            String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            // Insert evaluation targets
            bnEvaluationRepository.insertEvaluationsFromSession(bnNo, currentDateTime, userId);
        }

        group.setBnConfFg(status);
        if ("E".equals(status)) {
            group.setBnStatCd("E");
        }

        group.setUpdDtime(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
        group.setUpdId(userId);
        bnGroupRepository.save(group);
    }

    @Transactional
    public int endAllConfirmedClanJams(Long clanId, String userId) {
        com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(clanId, userId);
        com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId)
                .orElseThrow(() -> new RuntimeException("밴드 멤버 정보를 찾을 수 없습니다."));
        String role = clanUser.getCnUserRoleCd();
        if (!"01".equals(role) && !"02".equals(role)) {
            throw new RuntimeException("밴드장 또는 간부만 일괄 합주 종료를 수행할 수 있습니다.");
        }

        java.util.List<BnGroup> confirmedGroups = bnGroupRepository.findByCnNoAndBnConfFgAndBnStatCd(clanId, "Y", "A");
        if (confirmedGroups.isEmpty()) {
            return 0;
        }

        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        for (BnGroup group : confirmedGroups) {
            bnEvaluationRepository.insertEvaluationsFromSession(group.getBnNo(), currentDateTime, userId);
            group.setBnConfFg("E");
            group.setBnStatCd("E");
            group.setUpdDtime(currentDateTime);
            group.setUpdId(userId);
            bnGroupRepository.save(group);
        }

        return confirmedGroups.size();
    }

    @Transactional(readOnly = true)
    public boolean verifyBandPassword(Long bnNo, String password) {
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        if (!"Y".equals(group.getBnPasswdFg())) {
            return true; // No password needed
        }

        return password != null && password.equals(group.getBnPasswd());
    }

    @Transactional
    public void updateBand(Long bnNo, com.bandi.backend.dto.BandUpdateDto dto) {
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // Permission Check
        boolean isBandLeader = group.getBnLeaderId().equals(dto.getUserId());
        boolean isBandMember = isBandLeader || bnSessionRepository.findByBnNo(bnNo).stream()
                .anyMatch(s -> dto.getUserId().equals(s.getBnSessionJoinUserId()));

        boolean hasPermission = isBandMember;

        if (!hasPermission && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), dto.getUserId());
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null) {
                String role = clanUser.getCnUserRoleCd();
                if ("01".equals(role) || "02".equals(role)) {
                    hasPermission = true;
                }
            }
        }

        if (!hasPermission) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }

        // Update fields
        if (dto.getTitle() != null) {
            group.setBnNm(dto.getTitle());
        }

        if (dto.getDescription() != null) {
            group.setBnDesc(dto.getDescription());
        }

        if (dto.getAttachNo() != null) {
            group.setAttachNo(dto.getAttachNo());
        }

        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        group.setUpdDtime(currentDateTime);
        group.setUpdId(dto.getUserId());

        bnGroupRepository.save(group);
    }

    @Transactional
    public void kickBandMember(java.util.Map<String, Object> params) {
        Long bnNo = Long.valueOf(params.get("bnNo").toString());
        String requesterId = (String) params.get("requesterId");
        String targetUserId = (String) params.get("targetUserId");
        Integer sessionNo = params.get("sessionNo") != null ? Integer.valueOf(params.get("sessionNo").toString())
                : null;
        String sessionTypeCd = (String) params.get("sessionTypeCd");

        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // 1. Permission Check (Requester must be Band Leader OR Clan Leader/Executive)
        boolean hasPermission = false;

        // Check Band Leader
        if (group.getBnLeaderId().equals(requesterId)) {
            hasPermission = true;
        }

        // Check Clan Role
        if (!hasPermission && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), requesterId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);

            if (clanUser != null) {
                String role = clanUser.getCnUserRoleCd();
                if ("01".equals(role) || "02".equals(role)) {
                    hasPermission = true;
                }
            }
        }

        if (!hasPermission) {
            throw new RuntimeException("강제 퇴장 권한이 없습니다.");
        }

        // 2. Perform Kick (Same logic as cancelBand, but for targetUserId)
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        // Update BN_SESSION
        BnSession session = null;
        if (sessionNo != null) {
            session = bnSessionRepository.findById(Long.valueOf(sessionNo)).orElse(null);
        } else {
            java.util.List<BnSession> sessions = bnSessionRepository.findAll();
            for (BnSession s : sessions) {
                if (s.getBnNo().equals(bnNo) && s.getBnSessionTypeCd().equals(sessionTypeCd)) {
                    session = s;
                    break;
                }
            }
        }

        if (session != null) {
            // Only kick if the target user is actually in this session
            if (targetUserId.equals(session.getBnSessionJoinUserId())) {
                session.setBnSessionJoinUserId(null);
                session.setUpdDtime(currentDateTime);
                session.setUpdId(requesterId);
                bnSessionRepository.save(session);

                // 예약자 자동 승격: 가장 낮은 순번(BN_RSV_SESSION_NO ASC) 예약자를 자동 참여
                java.util.List<com.bandi.backend.entity.band.BnRsvSession> reservations = bnRsvSessionRepository
                        .findByBnNoAndBnSessionTypeCdOrderByBnRsvSessionNoAsc(
                                bnNo, session.getBnSessionTypeCd());

                if (!reservations.isEmpty()) {
                    com.bandi.backend.entity.band.BnRsvSession firstRsv = reservations.get(0);
                    String rsvUserId = firstRsv.getBnSessionRsvUserId();

                    // 세션에 예약자 참여 처리
                    session.setBnSessionJoinUserId(rsvUserId);
                    session.setUpdDtime(currentDateTime);
                    session.setUpdId(rsvUserId);
                    bnSessionRepository.save(session);

                    // BN_USER에 없으면 등록
                    com.bandi.backend.entity.band.BnUserId bnUserId = new com.bandi.backend.entity.band.BnUserId(
                            bnNo, rsvUserId);
                    if (!bnUserRepository.existsById(bnUserId)) {
                        BnUser newUser = new BnUser();
                        newUser.setBnNo(bnNo);
                        newUser.setBnUserId(rsvUserId);
                        newUser.setBnRoleCd("NORL");
                        newUser.setBnJoinDate(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")));
                        newUser.setBnUserStatCd("A");
                        newUser.setInsDtime(currentDateTime);
                        newUser.setInsId(rsvUserId);
                        newUser.setUpdDtime(currentDateTime);
                        newUser.setUpdId(rsvUserId);
                        bnUserRepository.save(newUser);
                    }

                    // 예약 레코드 삭제
                    bnRsvSessionRepository.delete(firstRsv);
                }
            }
        }

        // 3. Check if target user is still in ANY other session
        boolean stillInStats = bnSessionRepository.findAll().stream()
                .anyMatch(s -> s.getBnNo().equals(bnNo) &&
                        targetUserId.equals(s.getBnSessionJoinUserId()));

        // 4. Delete BN_USER only if NOT in any session
        if (!stillInStats) {
            com.bandi.backend.entity.band.BnUserId bnUserId = new com.bandi.backend.entity.band.BnUserId(bnNo,
                    targetUserId);
            if (bnUserRepository.existsById(bnUserId)) {
                bnUserRepository.deleteById(bnUserId);
            }
        }

        updateBandLeader(bnNo);
    }

    private void updateBandLeader(Long bnNo) {
        BnGroup group = bnGroupRepository.findById(bnNo).orElseThrow();

        // 1. Get all occupied sessions for this band
        java.util.List<BnSession> sessions = bnSessionRepository.findAll().stream()
                .filter(s -> s.getBnNo().equals(bnNo) && s.getBnSessionJoinUserId() != null)
                .collect(java.util.stream.Collectors.toList());

        if (sessions.isEmpty()) {
            return; // No members left
        }

        String newLeaderId;

        if ("CLAN".equals(group.getBnType())) {
            // ─── 밴드합주팀: 세션 우선순위 기반으로 방장 결정 ───────────────────
            // 2-1. Get Priority Map (COMM_ORDER)
            java.util.Map<String, Integer> orderMap = getSessionOrderMap();

            // 2-2. Sort by Order ASC, then by Update Time (First come first serve)
            sessions.sort((s1, s2) -> {
                int order1 = orderMap.getOrDefault(s1.getBnSessionTypeCd(), 999);
                int order2 = orderMap.getOrDefault(s2.getBnSessionTypeCd(), 999);
                if (order1 != order2) {
                    return Integer.compare(order1, order2);
                }
                return s1.getUpdDtime().compareTo(s2.getUpdDtime());
            });

            newLeaderId = sessions.get(0).getBnSessionJoinUserId();

            // 2-3. Update BN_GROUP.BN_LEADER_ID (밴드합주팀만 변경)
            if (!newLeaderId.equals(group.getBnLeaderId())) {
                group.setBnLeaderId(newLeaderId);
                group.setUpdDtime(java.time.LocalDateTime.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
                group.setUpdId("SYSTEM");
                bnGroupRepository.save(group);
            }
        } else {
            // ─── 자유합주팀: 최초 생성자(BN_LEADER_ID)를 방장으로 고정 ─────────
            // BN_LEADER_ID는 변경하지 않음 (최초 등록자가 항상 방장)
            newLeaderId = group.getBnLeaderId();
        }

        // 3. Update BN_USER Roles (공통: 방장/일반 역할 갱신)
        java.util.List<BnUser> users = bnUserRepository.findByBnNo(bnNo);
        for (BnUser user : users) {
            String newRole = user.getBnUserId().equals(newLeaderId) ? "LEAD" : "NORL";
            if (!newRole.equals(user.getBnRoleCd())) {
                user.setBnRoleCd(newRole);
                user.setUpdDtime(java.time.LocalDateTime.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
                user.setUpdId("SYSTEM");
                bnUserRepository.save(user);
            }
        }
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<com.bandi.backend.repository.projection.MyJamProjection> getMyJams(String userId, String keyword, org.springframework.data.domain.Pageable pageable) {
        return bnGroupRepository.findMyJams(userId, keyword, pageable);
    }

    // --- Jam Schedule Methods ---

    private final com.bandi.backend.repository.BnPlanScheduleRepository bnPlanScheduleRepository;
    private final com.bandi.backend.repository.BnPlanScheduleLikeRepository bnPlanScheduleLikeRepository;
    private final com.bandi.backend.repository.BnPlanScheduleTimeRepository bnPlanScheduleTimeRepository;

    @Transactional
    public void createSchedule(com.bandi.backend.dto.BandScheduleDto dto) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String bnSchDate = dto.getStartDate();
        String userId = dto.getUserId();
        Long bnNo = dto.getBnNo();

        // 1. Save BN_PLAN_SCHEDULE
        com.bandi.backend.entity.band.BnPlanSchedule planSchedule = new com.bandi.backend.entity.band.BnPlanSchedule();
        planSchedule.setBnNo(bnNo);
        planSchedule.setBnSchDate(bnSchDate);
        planSchedule.setInsDtime(currentDateTime);
        planSchedule.setInsId(userId);
        planSchedule.setUpdDtime(currentDateTime);
        planSchedule.setUpdId(userId);
        bnPlanScheduleRepository.save(planSchedule);

        // 2. Save BN_PLAN_SCHEDULE_LIKE
        com.bandi.backend.entity.band.BnPlanScheduleLike planLike = new com.bandi.backend.entity.band.BnPlanScheduleLike();
        planLike.setBnNo(bnNo);
        planLike.setBnSchDate(bnSchDate);
        planLike.setBnUserId(userId);
        planLike.setInsDtime(currentDateTime);
        planLike.setInsId(userId);
        planLike.setUpdDtime(currentDateTime);
        planLike.setUpdId(userId);
        bnPlanScheduleLikeRepository.save(planLike);

        // 3. Save BN_PLAN_SCHEDULE_TIME (Loop hours)
        // DTO start/end are "HH0000" / "HH5900" (6 chars)
        int startHour = Integer.parseInt(dto.getStartTime().substring(0, 2));
        int endHour = Integer.parseInt(dto.getEndTime().substring(0, 2));

        for (int hour = startHour; hour <= endHour; hour++) {
            String timeStr = String.format("%02d00", hour); // "HH00" format as per spec

            com.bandi.backend.entity.band.BnPlanScheduleTime planTime = new com.bandi.backend.entity.band.BnPlanScheduleTime();
            planTime.setBnNo(bnNo);
            planTime.setBnSchDate(bnSchDate);
            planTime.setBnUserId(userId);
            planTime.setBnSchTime(timeStr);
            planTime.setInsDtime(currentDateTime);
            planTime.setInsId(userId);
            planTime.setUpdDtime(currentDateTime);
            planTime.setUpdId(userId);

            bnPlanScheduleTimeRepository.save(planTime);
        }
    }

    @Transactional
    public void deleteSchedule(Long bnNo, String userId, String date) {
        // 1. Delete TIME records
        java.util.List<com.bandi.backend.entity.band.BnPlanScheduleTime> times = bnPlanScheduleTimeRepository
                .findByBnNo(bnNo);
        for (com.bandi.backend.entity.band.BnPlanScheduleTime t : times) {
            if (t.getBnUserId().equals(userId) && t.getBnSchDate().equals(date)) {
                bnPlanScheduleTimeRepository.delete(t);
            }
        }

        // 2. Delete LIKE record
        com.bandi.backend.entity.band.BnPlanScheduleLikeId likeId = new com.bandi.backend.entity.band.BnPlanScheduleLikeId(
                bnNo, date, userId);
        if (bnPlanScheduleLikeRepository.existsById(likeId)) {
            bnPlanScheduleLikeRepository.deleteById(likeId);
        }
    }

    @Transactional
    public void savePlanScheduleBatch(com.bandi.backend.dto.PlanScheduleBatchDto dto) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        Long bnNo = dto.getBnNo();
        String userId = dto.getUserId();

        // 1. 해당 합주팀에서 이 사용자의 기존 일정 시간 삭제
        java.util.List<com.bandi.backend.entity.band.BnPlanScheduleTime> userTimes = bnPlanScheduleTimeRepository.findByBnNo(bnNo).stream()
                .filter(t -> t.getBnUserId().equals(userId))
                .collect(java.util.stream.Collectors.toList());
        bnPlanScheduleTimeRepository.deleteAll(userTimes);

        // 사용자의 기존 Like 삭제
        java.util.List<com.bandi.backend.entity.band.BnPlanScheduleLike> userLikes = bnPlanScheduleLikeRepository.findAll().stream()
                .filter(l -> l.getBnNo().equals(bnNo) && l.getBnUserId().equals(userId))
                .collect(java.util.stream.Collectors.toList());
        bnPlanScheduleLikeRepository.deleteAll(userLikes);

        if (dto.getSlots() == null || dto.getSlots().isEmpty()) {
            return;
        }

        // 2. 날짜별 고유 목록 추출
        java.util.Set<String> uniqueDates = dto.getSlots().stream()
                .map(com.bandi.backend.dto.PlanScheduleBatchDto.PlanSlotDto::getDate)
                .collect(java.util.stream.Collectors.toSet());

        for (String dateStr : uniqueDates) {
            // BN_PLAN_SCHEDULE 존재 확인 후 저장
            com.bandi.backend.entity.band.BnPlanScheduleId planId = new com.bandi.backend.entity.band.BnPlanScheduleId(bnNo, dateStr);
            if (!bnPlanScheduleRepository.existsById(planId)) {
                com.bandi.backend.entity.band.BnPlanSchedule plan = new com.bandi.backend.entity.band.BnPlanSchedule();
                plan.setBnNo(bnNo);
                plan.setBnSchDate(dateStr);
                plan.setInsDtime(currentDateTime);
                plan.setInsId(userId);
                plan.setUpdDtime(currentDateTime);
                plan.setUpdId(userId);
                bnPlanScheduleRepository.save(plan);
            }

            // BN_PLAN_SCHEDULE_LIKE 저장
            com.bandi.backend.entity.band.BnPlanScheduleLike planLike = new com.bandi.backend.entity.band.BnPlanScheduleLike();
            planLike.setBnNo(bnNo);
            planLike.setBnSchDate(dateStr);
            planLike.setBnUserId(userId);
            planLike.setInsDtime(currentDateTime);
            planLike.setInsId(userId);
            planLike.setUpdDtime(currentDateTime);
            planLike.setUpdId(userId);
            bnPlanScheduleLikeRepository.save(planLike);
        }

        // 3. BN_PLAN_SCHEDULE_TIME 저장
        for (com.bandi.backend.dto.PlanScheduleBatchDto.PlanSlotDto slot : dto.getSlots()) {
            String timeFormat = slot.getTime();
            if (timeFormat.length() > 4) {
                timeFormat = timeFormat.substring(0, 4);
            }

            com.bandi.backend.entity.band.BnPlanScheduleTime planTime = new com.bandi.backend.entity.band.BnPlanScheduleTime();
            planTime.setBnNo(bnNo);
            planTime.setBnSchDate(slot.getDate());
            planTime.setBnUserId(userId);
            planTime.setBnSchTime(timeFormat);
            planTime.setInsDtime(currentDateTime);
            planTime.setInsId(userId);
            planTime.setUpdDtime(currentDateTime);
            planTime.setUpdId(userId);
            bnPlanScheduleTimeRepository.save(planTime);
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<com.bandi.backend.dto.BandScheduleDto> getSchedules(Long bnNo) {
        java.util.List<com.bandi.backend.entity.band.BnPlanScheduleTime> times = bnPlanScheduleTimeRepository
                .findByBnNo(bnNo);

        // Fetch user nicknames for convenience
        java.util.Map<String, String> userNickMap = new java.util.HashMap<>();

        return times.stream()
                .map(t -> {
                    String hourStr = t.getBnSchTime().substring(0, 2);
                    String startStr = hourStr + "0000";
                    String endStr = hourStr + "5900";

                    String nick = userNickMap.computeIfAbsent(t.getBnUserId(), uId -> {
                        return userRepository.findById(uId).map(com.bandi.backend.entity.member.User::getUserNickNm)
                                .orElse(uId);
                    });

                    return com.bandi.backend.dto.BandScheduleDto.builder()
                            .bnSchNo(0L)
                            .bnNo(t.getBnNo())
                            .title("합주조율")
                            .content("합주내용")
                            .startDate(t.getBnSchDate())
                            .startTime(startStr)
                            .endDate(t.getBnSchDate())
                            .endTime(endStr)
                            .allDayYn("P")
                            .userId(t.getBnUserId())
                            .userNickNm(nick)
                            .build();
                })
                .collect(java.util.stream.Collectors.toList());
    }

    // --- 최종 합주일정 확정 (BN_SCHEDULE) CRUD ---

    @Transactional
    public void createConfirmedSchedule(com.bandi.backend.dto.ConfirmedScheduleDto dto) {
        Long bnNo = dto.getBnNo();
        String userId = dto.getUserId();

        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // 방장 또는 밴드 간부 권한 체크
        boolean isLeader = group.getBnLeaderId().equals(userId);
        boolean canManage = isLeader;
        if (!canManage && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), userId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null && ("01".equals(clanUser.getCnUserRoleCd()) || "02".equals(clanUser.getCnUserRoleCd()))) {
                canManage = true;
            }
        }

        if (!canManage) {
            throw new RuntimeException("합주 일정 확정 권한이 없습니다. (방장 또는 밴드 간부만 가능)");
        }

        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        com.bandi.backend.entity.band.BandSchedule schedule = new com.bandi.backend.entity.band.BandSchedule();
        schedule.setBnNo(bnNo);
        schedule.setBnSchTitle((dto.getTitle() != null && !dto.getTitle().trim().isEmpty()) ? dto.getTitle().trim() : "합주 일정");
        schedule.setBnSchContent(dto.getContent());
        schedule.setBnSchSttDate(dto.getSttDate());
        schedule.setBnSchSttTime(dto.getSttTime());
        schedule.setBnSchEndDate(dto.getEndDate() != null ? dto.getEndDate() : dto.getSttDate());
        schedule.setBnSchEndTime(dto.getEndTime());
        schedule.setBnSchAllDayYn("N");
        schedule.setBnSchStatCd("A");
        schedule.setInsDtime(currentDateTime);
        schedule.setInsId(userId);
        schedule.setUpdDtime(currentDateTime);
        schedule.setUpdId(userId);

        bandScheduleRepository.save(schedule);
    }

    @Transactional(readOnly = true)
    public java.util.List<com.bandi.backend.dto.ConfirmedScheduleDto> getConfirmedSchedules(Long bnNo) {
        java.util.List<com.bandi.backend.entity.band.BandSchedule> list = bandScheduleRepository.findByBnNo(bnNo);

        return list.stream()
                .filter(s -> !"D".equals(s.getBnSchStatCd()))
                .sorted(java.util.Comparator.comparing(com.bandi.backend.entity.band.BandSchedule::getBnSchSttDate)
                        .thenComparing(s -> s.getBnSchSttTime() != null ? s.getBnSchSttTime() : "0000"))
                .map(s -> com.bandi.backend.dto.ConfirmedScheduleDto.builder()
                        .schNo(s.getBnSchNo())
                        .bnNo(s.getBnNo())
                        .title(s.getBnSchTitle())
                        .content(s.getBnSchContent())
                        .sttDate(s.getBnSchSttDate())
                        .sttTime(s.getBnSchSttTime())
                        .endDate(s.getBnSchEndDate())
                        .endTime(s.getBnSchEndTime())
                        .allDayYn(s.getBnSchAllDayYn())
                        .statCd(s.getBnSchStatCd())
                        .userId(s.getInsId())
                        .build())
                .collect(java.util.stream.Collectors.toList());
    }

    @Transactional
    public void deleteConfirmedSchedule(Long bnNo, Long schNo, String userId) {
        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // 권한 체크
        boolean isLeader = group.getBnLeaderId().equals(userId);
        boolean canManage = isLeader;
        if (!canManage && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), userId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null && ("01".equals(clanUser.getCnUserRoleCd()) || "02".equals(clanUser.getCnUserRoleCd()))) {
                canManage = true;
            }
        }

        if (!canManage) {
            throw new RuntimeException("삭제 권한이 없습니다.");
        }

        bandScheduleRepository.deleteById(schNo);
    }

    /**
     * 세션 예약 등록
     */
    @Transactional
    public void reserveSession(Long bnNo, String sessionTypeCd, String userId) {
        String currentDateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        BnGroup group = bnGroupRepository.findById(bnNo)
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        if ("Y".equals(group.getBnConfFg())) {
            throw new RuntimeException("확정된 합주는 예약할 수 없습니다.");
        }

        // 연합 합주방: 연합 채팅방 참여자만 대기 예약 가능 (일반 합주방은 기존 조건 그대로)
        if (group.getUnionNo() != null) {
            unionService.requireUnionJamParticipant(group.getUnionNo(), userId);
        }

        // 중복 예약 방지
        bnRsvSessionRepository.findByBnNoAndBnSessionTypeCdAndBnSessionRsvUserId(bnNo, sessionTypeCd, userId)
                .ifPresent(r -> {
                    throw new RuntimeException("이미 예약하셨습니다.");
                });

        // 이미 세션에 참여 중인 경우 예약 불가
        boolean alreadyInSession = bnSessionRepository.findAll().stream()
                .anyMatch(s -> s.getBnNo().equals(bnNo)
                        && s.getBnSessionTypeCd().equals(sessionTypeCd)
                        && userId.equals(s.getBnSessionJoinUserId()));
        if (alreadyInSession) {
            throw new RuntimeException("이미 참여 중인 세션입니다.");
        }

        com.bandi.backend.entity.band.BnRsvSession rsv = new com.bandi.backend.entity.band.BnRsvSession();
        rsv.setBnNo(bnNo);
        rsv.setBnSessionTypeCd(sessionTypeCd);
        rsv.setBnSessionRsvUserId(userId);
        rsv.setInsDtime(currentDateTime);
        rsv.setInsId(userId);
        rsv.setUpdDtime(currentDateTime);
        rsv.setUpdId(userId);

        bnRsvSessionRepository.save(rsv);
    }

    /**
     * 세션별 예약자 목록 조회
     */
    @Transactional(readOnly = true)
    public com.bandi.backend.dto.BnRsvSessionDto getReservations(Long bnNo, String sessionTypeCd) {
        java.util.List<com.bandi.backend.entity.band.BnRsvSession> list;
        if (sessionTypeCd == null || sessionTypeCd.isEmpty()) {
            list = bnRsvSessionRepository.findByBnNoOrderByBnRsvSessionNoAsc(bnNo);
        } else {
            list = bnRsvSessionRepository.findByBnNoAndBnSessionTypeCdOrderByBnRsvSessionNoAsc(bnNo, sessionTypeCd);
        }

        String displaySessionName = (sessionTypeCd == null || sessionTypeCd.isEmpty()) ? "전체"
                : getSessionInfo(sessionTypeCd)[0];

        java.util.List<com.bandi.backend.dto.BnRsvSessionDto.ReservationItem> items = list.stream()
                .map(r -> com.bandi.backend.dto.BnRsvSessionDto.ReservationItem.builder()
                        .rsvNo(r.getBnRsvSessionNo())
                        .userId(r.getBnSessionRsvUserId())
                        .userNickNm(getUserNickname(r.getBnSessionRsvUserId()))
                        .sessionName(getSessionInfo(r.getBnSessionTypeCd())[0])
                        .build())
                .collect(java.util.stream.Collectors.toList());

        return com.bandi.backend.dto.BnRsvSessionDto.builder()
                .bnNo(bnNo)
                .sessionTypeCd(sessionTypeCd)
                .sessionName(displaySessionName)
                .reservations(items)
                .build();
    }

    /**
     * 예약 삭제 (관리자)
     */
    @Transactional
    public void cancelReservation(Long rsvNo, String requesterId) {
        com.bandi.backend.entity.band.BnRsvSession rsv = bnRsvSessionRepository.findById(rsvNo)
                .orElseThrow(() -> new RuntimeException("예약을 찾을 수 없습니다."));

        BnGroup group = bnGroupRepository.findById(rsv.getBnNo())
                .orElseThrow(() -> new RuntimeException("합주 정보를 찾을 수 없습니다."));

        // 관리자(방장/밴드장/간부) 또는 본인만 삭제 가능
        boolean hasPermission = group.getBnLeaderId().equals(requesterId)
                || rsv.getBnSessionRsvUserId().equals(requesterId);

        if (!hasPermission && "CLAN".equals(group.getBnType()) && group.getCnNo() != null) {
            com.bandi.backend.entity.clan.ClanUserId clanUserId = new com.bandi.backend.entity.clan.ClanUserId(
                    group.getCnNo(), requesterId);
            com.bandi.backend.entity.clan.ClanUser clanUser = clanUserRepository.findById(clanUserId).orElse(null);
            if (clanUser != null
                    && ("01".equals(clanUser.getCnUserRoleCd()) || "02".equals(clanUser.getCnUserRoleCd()))) {
                hasPermission = true;
            }
        }

        if (!hasPermission) {
            throw new RuntimeException("예약 삭제 권한이 없습니다.");
        }

        bnRsvSessionRepository.delete(rsv);
    }

    public java.util.List<com.bandi.backend.dto.UpcomingScheduleDto> getMyUpcomingSchedules(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return java.util.Collections.emptyList();
        }

        String todayStr = java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String currentDateTimeStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        java.time.LocalDate today = java.time.LocalDate.now();

        // 1. Find all user's jams (including clan jams & free jams)
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 100);
        org.springframework.data.domain.Page<com.bandi.backend.repository.projection.MyJamProjection> myJamsPage =
                bnGroupRepository.findMyJams(userId, null, pageable);

        if (myJamsPage == null || myJamsPage.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        java.util.List<com.bandi.backend.repository.projection.MyJamProjection> myJams = (myJamsPage != null) ? myJamsPage.getContent() : java.util.Collections.emptyList();
        java.util.Map<Long, com.bandi.backend.repository.projection.MyJamProjection> jamMap = new java.util.HashMap<>();
        java.util.List<Long> bnNos = new java.util.ArrayList<>();

        for (com.bandi.backend.repository.projection.MyJamProjection pj : myJams) {
            if (pj.getBnNo() != null) {
                jamMap.put(pj.getBnNo(), pj);
                bnNos.add(pj.getBnNo());
            }
        }

        java.util.Map<String, com.bandi.backend.dto.UpcomingScheduleDto> dateGroupMap = new java.util.HashMap<>();

        // 2. Check Studio Reservations (사용자 합주팀 예약 + 사용자 본인 예약 모두 수집)
        java.util.List<com.bandi.backend.entity.band.BnReservation> reservations = new java.util.ArrayList<>();
        if (!bnNos.isEmpty()) {
            java.util.List<com.bandi.backend.entity.band.BnReservation> bandResvs = bnReservationRepository.findByBnNoIn(bnNos);
            if (bandResvs != null) {
                reservations.addAll(bandResvs);
            }
        }
        java.util.List<com.bandi.backend.entity.band.BnReservation> userResvs = bnReservationRepository.findByUserIdOrderByInsDtimeDesc(userId);
        if (userResvs != null) {
            for (com.bandi.backend.entity.band.BnReservation ur : userResvs) {
                if (reservations.stream().noneMatch(r -> r.getResvNo().equals(ur.getResvNo()))) {
                    reservations.add(ur);
                }
            }
        }

        for (com.bandi.backend.entity.band.BnReservation resv : reservations) {
            if (resv.getUseDate() == null) {
                continue;
            }

            // 현재 시간보다 이미 지난 예약 건은 제외 (오늘 남은 시간대 + 내일/모레/미래 모든 날짜 포함)
            String resvDateTime = resv.getUseDate() + (resv.getSttTime() != null && resv.getSttTime().length() >= 4 ? resv.getSttTime().substring(0, 4) : "2359");
            if (resvDateTime.compareTo(currentDateTimeStr) < 0) {
                continue;
            }

            // 취소, 거절 상태 제외
            if ("CAN".equalsIgnoreCase(resv.getResvStatFg()) || "C".equalsIgnoreCase(resv.getResvStatFg()) || "REJ".equalsIgnoreCase(resv.getResvStatFg())) {
                continue;
            }

            com.bandi.backend.repository.projection.MyJamProjection jam = resv.getBnNo() != null ? jamMap.get(resv.getBnNo()) : null;

            // Studio & Room info
            String studioName = "합주실";
            if (resv.getRoomNo() != null) {
                com.bandi.backend.entity.band.BnRoom room = bnRoomRepository.findById(resv.getRoomNo()).orElse(null);
                if (room != null) {
                    com.bandi.backend.entity.band.BnStudio studio = bnStudioRepository.findById(room.getStudioNo()).orElse(null);
                    if (studio != null) {
                        studioName = studio.getStudioNm() + " " + (room.getRoomNm() != null ? room.getRoomNm() : "");
                    } else {
                        studioName = room.getRoomNm() != null ? room.getRoomNm() : "합주실";
                    }
                }
            }

            // Participant count
            int pCount = 1;
            if (resv.getBnNo() != null) {
                java.util.List<BnSession> sessions = bnSessionRepository.findByBnNo(resv.getBnNo());
                if (sessions != null) {
                    int count = 0;
                    for (BnSession s : sessions) {
                        if (s.getBnSessionJoinUserId() != null && !s.getBnSessionJoinUserId().isEmpty()) {
                            count++;
                        }
                    }
                    if (count > 0) pCount = count;
                }
            }

            String dDay = calculateDDay(today, resv.getUseDate());
            String dateStr = formatScheduleDateStr(resv.getUseDate(), resv.getSttTime(), resv.getEndTime());

            String jamTitle = jam != null ? jam.getBnNm() : studioName.trim();
            String songTitle = jam != null ? jam.getBnSongNm() : "";
            String artist = jam != null ? jam.getBnSingerNm() : "";
            String isClan = (jam != null && "CLAN".equals(jam.getBnType())) ? "Y" : "N";
            Long jamId = jam != null ? jam.getBnNo() : (resv.getBnNo() != null ? resv.getBnNo() : 0L);

            com.bandi.backend.dto.UpcomingScheduleDto dto = com.bandi.backend.dto.UpcomingScheduleDto.builder()
                    .type("RESERVATION")
                    .jamId(jamId)
                    .jamTitle(jamTitle)
                    .songTitle(songTitle)
                    .artist(artist)
                    .dDay(dDay)
                    .dateStr(dateStr)
                    .studioName(studioName.trim())
                    .statusLabel("예약 확정")
                    .participantCount(pCount)
                    .targetDate(resvDateTime)
                    .isClan(isClan)
                    .build();

            String key = (resv.getBnNo() != null ? resv.getBnNo() : resv.getResvNo()) + "_" + resv.getUseDate();
            dateGroupMap.put(key, dto);
        }

        // 3. Check Band Schedules
        for (Long bnNo : bnNos) {
            java.util.List<com.bandi.backend.entity.band.BandSchedule> schList = bandScheduleRepository.findByBnNo(bnNo);
            if (schList != null) {
                for (com.bandi.backend.entity.band.BandSchedule sch : schList) {
                    if (sch.getBnSchSttDate() == null) {
                        continue;
                    }

                    // 현재 시간보다 이미 지난 일정 건은 제외
                    String schDateTime = sch.getBnSchSttDate() + (sch.getBnSchSttTime() != null && sch.getBnSchSttTime().length() >= 4 ? sch.getBnSchSttTime().substring(0, 4) : "2359");
                    if (schDateTime.compareTo(currentDateTimeStr) < 0) {
                        continue;
                    }

                    if ("D".equals(sch.getBnSchStatCd()) || "C".equals(sch.getBnSchStatCd())) {
                        continue;
                    }

                    String key = bnNo + "_" + sch.getBnSchSttDate();
                    // Reservation has priority over Schedule on the same date!
                    if (dateGroupMap.containsKey(key)) {
                        continue;
                    }

                    com.bandi.backend.repository.projection.MyJamProjection jam = jamMap.get(bnNo);
                    if (jam == null) continue;

                    java.util.List<BnSession> sessions = bnSessionRepository.findByBnNo(bnNo);
                    int pCount = 0;
                    if (sessions != null) {
                        for (BnSession s : sessions) {
                            if (s.getBnSessionJoinUserId() != null && !s.getBnSessionJoinUserId().isEmpty()) {
                                pCount++;
                            }
                        }
                    }
                    if (pCount == 0) pCount = 1;

                    String dDay = calculateDDay(today, sch.getBnSchSttDate());
                    String dateStr = formatScheduleDateStr(sch.getBnSchSttDate(), sch.getBnSchSttTime(), sch.getBnSchEndTime());
                    String studioName = (sch.getBnSchTitle() != null && !sch.getBnSchTitle().isEmpty())
                            ? sch.getBnSchTitle() : "합주실 일정";

                    com.bandi.backend.dto.UpcomingScheduleDto dto = com.bandi.backend.dto.UpcomingScheduleDto.builder()
                            .type("SCHEDULE")
                            .jamId(jam.getBnNo())
                            .jamTitle(jam.getBnNm())
                            .songTitle(jam.getBnSongNm())
                            .artist(jam.getBnSingerNm())
                            .dDay(dDay)
                            .dateStr(dateStr)
                            .studioName(studioName.trim())
                            .statusLabel("일정 조율 완료")
                            .participantCount(pCount)
                            .targetDate(sch.getBnSchSttDate() + (sch.getBnSchSttTime() != null ? sch.getBnSchSttTime() : "0000"))
                            .isClan("CLAN".equals(jam.getBnType()) ? "Y" : "N")
                            .build();

                    dateGroupMap.put(key, dto);
                }
            }
        }

        java.util.List<com.bandi.backend.dto.UpcomingScheduleDto> results = new java.util.ArrayList<>(dateGroupMap.values());
        results.sort(java.util.Comparator.comparing(com.bandi.backend.dto.UpcomingScheduleDto::getTargetDate));

        return results;
    }

    private String calculateDDay(java.time.LocalDate today, String targetDateStr) {
        try {
            java.time.LocalDate targetDate = java.time.LocalDate.parse(targetDateStr, DateTimeFormatter.ofPattern("yyyyMMdd"));
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, targetDate);
            if (days == 0) return "D-DAY";
            if (days > 0) return "D-" + days;
            return "D+" + Math.abs(days);
        } catch (Exception e) {
            return "D-0";
        }
    }

    private String formatScheduleDateStr(String dateStr, String sttTime, String endTime) {
        try {
            if (dateStr == null || dateStr.length() < 8) return dateStr != null ? dateStr : "";
            java.time.LocalDate date = java.time.LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("yyyyMMdd"));
            String[] dayNames = {"월", "화", "수", "목", "금", "토", "일"};
            String dayName = dayNames[date.getDayOfWeek().getValue() - 1];

            String timeFormatted = "";
            if (sttTime != null && sttTime.length() >= 4) {
                int sttH = Integer.parseInt(sttTime.substring(0, 2));
                int sttM = Integer.parseInt(sttTime.substring(2, 4));
                String sttStr = String.format("%02d:%02d", sttH, sttM);

                if (endTime != null && endTime.length() >= 4) {
                    int endH = Integer.parseInt(endTime.substring(0, 2));
                    int endM = Integer.parseInt(endTime.substring(2, 4));
                    timeFormatted = String.format(" %s ~ %02d:%02d", sttStr, endH, endM);
                } else {
                    timeFormatted = String.format(" %s", sttStr);
                }
            }

            return String.format("%d월 %d일 (%s)%s", date.getMonthValue(), date.getDayOfMonth(), dayName, timeFormatted);
        } catch (Exception e) {
            return dateStr;
        }
    }
}
