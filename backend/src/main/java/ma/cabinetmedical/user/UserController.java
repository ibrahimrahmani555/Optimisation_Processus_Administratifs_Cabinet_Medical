package ma.cabinetmedical.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.cabinetmedical.user.UserDtos.CreateUserRequest;
import ma.cabinetmedical.user.UserDtos.UpdateUserRequest;
import ma.cabinetmedical.user.UserDtos.UpdateUserStatusRequest;
import ma.cabinetmedical.user.UserDtos.UserPage;
import ma.cabinetmedical.user.UserDtos.UserResponse;
import ma.cabinetmedical.user.UserDtos.UserStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    UserPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
                  @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
                  @RequestParam(required = false) String search,
                  @RequestParam(required = false) Role role,
                  @RequestParam(required = false) UUID cabinetId,
                  @RequestParam(defaultValue = "ALL") UserStatus status,
                  @RequestParam(defaultValue = "createdAt,desc") String sort,
                  JwtAuthenticationToken authentication) {
        return userService.list(search, role, cabinetId, status, pageable(page, size, sort), actorId(authentication));
    }

    @GetMapping("/{id}")
    UserResponse get(@PathVariable UUID id, JwtAuthenticationToken authentication) {
        return userService.get(id, actorId(authentication));
    }

    @PostMapping
    UserResponse create(@Valid @RequestBody CreateUserRequest request,
                        JwtAuthenticationToken authentication) {
        return userService.create(request, actorId(authentication));
    }

    @PutMapping("/{id}")
    UserResponse update(@PathVariable UUID id,
                        @Valid @RequestBody UpdateUserRequest request,
                        JwtAuthenticationToken authentication) {
        return userService.update(id, request, actorId(authentication));
    }

    @PatchMapping("/{id}/status")
    UserResponse updateStatus(@PathVariable UUID id,
                              @Valid @RequestBody UpdateUserStatusRequest request,
                              JwtAuthenticationToken authentication) {
        return userService.updateStatus(id, request, actorId(authentication));
    }

    private Pageable pageable(int page, int size, String sort) {
        String[] parts = sort.split(",", 2);
        String field = parts[0].trim();
        if (!UserRepository.ADMIN_SORT_FIELDS.contains(field)) {
            throw new IllegalArgumentException("Champ de tri invalide");
        }
        Sort.Direction direction;
        if (parts.length == 1 || "desc".equalsIgnoreCase(parts[1].trim())) {
            direction = Sort.Direction.DESC;
        } else if ("asc".equalsIgnoreCase(parts[1].trim())) {
            direction = Sort.Direction.ASC;
        } else {
            throw new IllegalArgumentException("Direction de tri invalide");
        }
        return PageRequest.of(page, size, Sort.by(direction, field));
    }

    private UUID actorId(JwtAuthenticationToken authentication) {
        return UUID.fromString(authentication.getToken().getSubject());
    }
}
