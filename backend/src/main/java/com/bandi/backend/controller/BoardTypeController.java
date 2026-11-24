package com.bandi.backend.controller;

import com.bandi.backend.dto.BoardTypeCreateDto;
import com.bandi.backend.service.BoardTypeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 게시판 유형(사용자 개설 게시판) API
 */
@Slf4j
@RestController
@RequestMapping("/api/board-types")
@RequiredArgsConstructor
public class BoardTypeController {

    private final BoardTypeService boardTypeService;

    /** 메인 화면 인기 게시판 TOP N */
    @GetMapping("/top")
    public ResponseEntity<?> getTop(@RequestParam(defaultValue = "5") int size) {
        return handle(() -> ResponseEntity.ok(boardTypeService.getTopBoardTypes(size)));
    }

    /** 게시판 목록 (keyword 검색, sort: POPULAR | NEWEST | MINE) */
    @GetMapping
    public ResponseEntity<?> getList(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "POPULAR") String sort,
            @RequestParam(required = false) String userId) {
        return handle(() -> ResponseEntity.ok(boardTypeService.getBoardTypes(keyword, sort, userId)));
    }

    /** 게시판 이름 사용 가능 여부 */
    @GetMapping("/check-name")
    public ResponseEntity<?> checkName(@RequestParam String name) {
        return handle(() -> ResponseEntity.ok(Map.of("available", boardTypeService.isNameAvailable(name))));
    }

    /** 게시판 상세 */
    @GetMapping("/{boardTypeNo:\\d+}")
    public ResponseEntity<?> getDetail(@PathVariable Long boardTypeNo) {
        return handle(() -> ResponseEntity.ok(boardTypeService.getBoardType(boardTypeNo)));
    }

    /** 게시판 개설 */
    @PostMapping
    public ResponseEntity<?> create(@RequestBody BoardTypeCreateDto request) {
        return handle(() -> ResponseEntity.ok(boardTypeService.createBoardType(request)));
    }

    /** 입력 오류 400, 권한 403, 이름 중복 409, 그 외 500 (내부 오류 내용은 노출하지 않음) */
    private ResponseEntity<?> handle(Supplier<ResponseEntity<?>> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("게시판 유형 처리 중 오류", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "게시판 처리 중 오류가 발생했습니다."));
        }
    }
}
