package ma.cabinetmedical.user;

import ma.cabinetmedical.audit.AuditAction;
import ma.cabinetmedical.audit.AuditLog;
import ma.cabinetmedical.audit.AuditLogRepository;
import ma.cabinetmedical.cabinet.Cabinet;
import ma.cabinetmedical.cabinet.CabinetNotFoundException;
import ma.cabinetmedical.cabinet.CabinetRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static ma.cabinetmedical.user.UserDtos.*;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final CabinetRepository cabinetRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       CabinetRepository cabinetRepository,
                       AuditLogRepository auditLogRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.cabinetRepository = cabinetRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserPage list(String search, Role role, UUID cabinetId, UserStatus status,
                         Pageable pageable, UUID actorId) {
        requireActiveAdmin(actorId);
        Boolean active = status == null || status == UserStatus.ALL
                ? null
                : status == UserStatus.ACTIVE;
        String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
        Page<User> users = userRepository.findForAdmin(normalizedSearch, role, cabinetId, active, pageable);
        return new UserPage(
                users.getContent().stream().map(UserResponse::from).toList(),
                users.getNumber(),
                users.getSize(),
                users.getTotalElements(),
                users.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id, UUID actorId) {
        requireActiveAdmin(actorId);
        return userRepository.findWithCabinetById(id)
                .map(UserResponse::from)
                .orElseThrow(UserNotFoundException::new);
    }

    @Transactional
    public UserResponse create(CreateUserRequest request, UUID actorId) {
        User actor = requireActiveAdmin(actorId);
        validateProfile(request.firstName(), request.lastName(), request.email());
        if (request.password() == null || request.password().length() < 12 || request.password().length() > 200) {
            throw new UserManagementRuleException("Le mot de passe initial doit contenir entre 12 et 200 caractères");
        }
        requireAssignableRole(request.role());

        Cabinet cabinet = requireActiveCabinet(request.cabinetId());
        String email = User.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateUserEmailException();
        }

        User user = userRepository.save(new User(
                cabinet,
                request.firstName().trim(),
                request.lastName().trim(),
                email,
                passwordEncoder.encode(request.password()),
                request.role()
        ));
        audit(actor, AuditAction.CREATED, user);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request, UUID actorId) {
        User actor = requireActiveAdmin(actorId);
        User user = userRepository.findWithCabinetById(id).orElseThrow(UserNotFoundException::new);
        validateProfile(request.firstName(), request.lastName(), request.email());
        requireRole(request.role());

        boolean cabinetChanged = !user.getCabinet().getId().equals(request.cabinetId());
        if (user.getId().equals(actor.getId()) && cabinetChanged) {
            throw new UserManagementRuleException("Un administrateur ne peut pas modifier son propre cabinet");
        }
        Cabinet cabinet = cabinetChanged
                ? requireActiveCabinet(request.cabinetId())
                : cabinetRepository.findById(request.cabinetId()).orElseThrow(CabinetNotFoundException::new);

        String email = User.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(email, user.getId())) {
            throw new DuplicateUserEmailException();
        }

        if (request.role() == Role.ADMIN && user.getRole() != Role.ADMIN) {
            throw new UserManagementRuleException("La création ou la promotion au rôle ADMIN n'est pas autorisée");
        }
        if (user.getRole() == Role.ADMIN && request.role() != Role.ADMIN) {
            if (user.getId().equals(actor.getId())) {
                throw new UserManagementRuleException("Un administrateur ne peut pas modifier son propre rôle");
            }
            if (user.isActive() && activeAdminsForUpdate().size() <= 1) {
                throw new UserManagementRuleException("Le dernier administrateur actif ne peut pas être rétrogradé");
            }
        }

        user.updateProfile(cabinet, request.firstName().trim(), request.lastName().trim(), email, request.role());
        user = userRepository.save(user);
        audit(actor, AuditAction.UPDATED, user);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateStatus(UUID id, UpdateUserStatusRequest request, UUID actorId) {
        User actor = requireActiveAdmin(actorId);
        User user = userRepository.findWithCabinetById(id).orElseThrow(UserNotFoundException::new);
        if (request.active() == null) {
            throw new UserManagementRuleException("Le statut est obligatoire");
        }
        if (user.isActive() == request.active()) {
            throw new UserManagementRuleException("Le compte est déjà dans cet état");
        }
        if (!request.active() && user.getId().equals(actor.getId())) {
            throw new UserManagementRuleException("Un administrateur ne peut pas désactiver son propre compte");
        }
        if (request.active() && !user.getCabinet().isActive()) {
            throw new UserManagementRuleException("Un utilisateur ne peut pas être activé dans un cabinet inactif");
        }
        if (!request.active() && user.getRole() == Role.ADMIN && user.isActive()
                && activeAdminsForUpdate().size() <= 1) {
            throw new UserManagementRuleException("Le dernier administrateur actif ne peut pas être désactivé");
        }

        user.setActive(request.active());
        user = userRepository.save(user);
        audit(actor, request.active() ? AuditAction.ACTIVATED : AuditAction.DEACTIVATED, user);
        return UserResponse.from(user);
    }

    private User requireActiveAdmin(UUID actorId) {
        User actor = userRepository.findWithCabinetById(actorId).orElseThrow(UserNotFoundException::new);
        if (actor.getRole() != Role.ADMIN || !actor.isActive() || !actor.getCabinet().isActive()) {
            throw new AccessDeniedException("Accès réservé à un administrateur actif");
        }
        return actor;
    }

    private Cabinet requireActiveCabinet(UUID cabinetId) {
        Cabinet cabinet = cabinetRepository.findById(cabinetId).orElseThrow(CabinetNotFoundException::new);
        if (!cabinet.isActive()) {
            throw new UserManagementRuleException("Le cabinet sélectionné est inactif");
        }
        return cabinet;
    }

    private List<User> activeAdminsForUpdate() {
        return userRepository.findActiveByRoleForUpdate(Role.ADMIN);
    }

    private void requireAssignableRole(Role role) {
        requireRole(role);
        if (role == Role.ADMIN) {
            throw new UserManagementRuleException("La création au rôle ADMIN n'est pas autorisée");
        }
    }

    private void requireRole(Role role) {
        if (role == null) {
            throw new UserManagementRuleException("Le rôle est obligatoire");
        }
    }

    private void validateProfile(String firstName, String lastName, String email) {
        if (firstName == null || firstName.isBlank() || firstName.trim().length() > 80) {
            throw new UserManagementRuleException("Le prénom est obligatoire et ne doit pas dépasser 80 caractères");
        }
        if (lastName == null || lastName.isBlank() || lastName.trim().length() > 80) {
            throw new UserManagementRuleException("Le nom est obligatoire et ne doit pas dépasser 80 caractères");
        }
        if (email == null || email.isBlank() || User.normalizeEmail(email).length() > 190) {
            throw new UserManagementRuleException("L'adresse e-mail est obligatoire et ne doit pas dépasser 190 caractères");
        }
    }

    private void audit(User actor, AuditAction action, User target) {
        String operation = switch (action) {
            case CREATED -> "Création";
            case UPDATED -> "Modification";
            case ACTIVATED -> "Activation";
            case DEACTIVATED -> "Désactivation";
        };
        auditLogRepository.save(new AuditLog(
                actor.getId(),
                actor.getFirstName() + " " + actor.getLastName(),
                action,
                "USER",
                operation + " du compte utilisateur " + target.getId()
        ));
    }
}
