package com.daymate.backend.admin;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.daymate.backend.common.JwtSubjectExtractor;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    AdminService.OverviewResponse overview() {
        return adminService.getOverview();
    }

    @GetMapping("/users")
    List<AdminService.AdminUserSummary> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status) {
        return adminService.listUsers(search, role, status);
    }

    @PatchMapping("/users/{userId}")
    AdminService.AdminUserSummary updateUser(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @RequestBody UpdateUserRequest request) {
        UUID actingAdminId = JwtSubjectExtractor.extractUserId(jwt);
        return adminService.updateUser(
                actingAdminId,
                userId,
                new AdminService.UpdateUserCommand(request.role(), request.enabled(), request.emailVerified()));
    }

    @DeleteMapping("/users/{userId}")
    ResponseEntity<Void> deleteUser(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId) {
        adminService.deleteUser(JwtSubjectExtractor.extractUserId(jwt), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{userId}/revoke-sessions")
    RevokedSessionsResponse revokeUserSessions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId) {
        int revoked = adminService.revokeUserSessions(JwtSubjectExtractor.extractUserId(jwt), userId);
        return new RevokedSessionsResponse(revoked);
    }

    @GetMapping("/tasks")
    List<AdminService.AdminTaskSummary> listTasks(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status) {
        return adminService.listTasks(search, priority, category, status);
    }

    @PatchMapping("/tasks/{taskId}/toggle")
    AdminService.AdminTaskSummary toggleTask(@PathVariable Long taskId) {
        return adminService.toggleTask(taskId);
    }

    @DeleteMapping("/tasks/{taskId}")
    ResponseEntity<Void> deleteTask(@PathVariable Long taskId) {
        adminService.deleteTask(taskId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    List<AdminService.AdminSessionSummary> listSessions(
            @RequestParam(required = false, defaultValue = "all") String status,
            @RequestParam(required = false) String search) {
        return adminService.listSessions(status, search);
    }

    @PostMapping("/sessions/{sessionId}/revoke")
    ResponseEntity<Void> revokeSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID sessionId) {
        UUID actingSessionId = null;
        String sid = jwt.getClaimAsString("sid");
        if (sid != null && !sid.isBlank()) {
            actingSessionId = UUID.fromString(sid);
        }
        adminService.revokeSession(actingSessionId, sessionId);
        return ResponseEntity.noContent().build();
    }

    record UpdateUserRequest(String role, Boolean enabled, Boolean emailVerified) {
    }

    record RevokedSessionsResponse(int revokedCount) {
    }
}
