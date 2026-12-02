package ma.cabinetmedical.user;

import ma.cabinetmedical.audit.AuditAction;
import ma.cabinetmedical.audit.AuditLog;
import ma.cabinetmedical.audit.AuditLogRepository;
import ma.cabinetmedical.cabinet.Cabinet;
import ma.cabinetmedical.cabinet.CabinetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static ma.cabinetmedical.user.UserDtos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock UserRepository userRepository;
    @Mock CabinetRepository cabinetRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock PasswordEncoder passwordEncoder;

    @InjectMocks UserService userService;

    private Cabinet cabinet;
    private User admin;
    private User doctor;

    @BeforeEach
    void setUp() {
        cabinet = new Cabinet("Cabinet Alpha");
        admin = new User(cabinet, "Admin", "Global", "admin@example.ma", "admin-hash", Role.ADMIN);
        doctor = new User(cabinet, "Amine", "Bennani", "amine@example.ma", "doctor-hash", Role.MEDECIN);
        lenient().when(userRepository.findWithCabinetById(admin.getId())).thenReturn(Optional.of(admin));
    }

    @Test
    void listsUsersWithNormalizedSearchAndStatusFilter() {
        when(userRepository.findForAdmin("amine", Role.MEDECIN, cabinet.getId(), false,
                PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(doctor), PageRequest.of(0, 10), 1));

        UserPage page = userService.list(
                "  amine  ", Role.MEDECIN, cabinet.getId(), UserStatus.INACTIVE, PageRequest.of(0, 10), admin.getId()
        );

        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.content()).singleElement().satisfies(response -> {
            assertThat(response.email()).isEqualTo("amine@example.ma");
            assertThat(response.cabinetName()).isEqualTo("Cabinet Alpha");
        });
    }

    @Test
    void createsOnlyAssignableUsersWithHashedPasswordAndAudit() {
        CreateUserRequest request = new CreateUserRequest(
                " Sara ", " El Fassi ", " SARA@EXAMPLE.MA ", "InitialPassword123", Role.SECRETAIRE, cabinet.getId()
        );
        when(cabinetRepository.findById(cabinet.getId())).thenReturn(Optional.of(cabinet));
        when(userRepository.existsByEmailIgnoreCase("sara@example.ma")).thenReturn(false);
        when(passwordEncoder.encode("InitialPassword123")).thenReturn("bcrypt-hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.create(request, admin.getId());

        assertThat(response.firstName()).isEqualTo("Sara");
        assertThat(response.email()).isEqualTo("sara@example.ma");
        verify(passwordEncoder).encode("InitialPassword123");
        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo(AuditAction.CREATED);
        assertThat(auditCaptor.getValue().getEntityType()).isEqualTo("USER");
        assertThat(auditCaptor.getValue().getDescription()).doesNotContain("InitialPassword123", "bcrypt-hash");
    }

    @Test
    void refusesAdminCreationBeforePersistingOrEncodingPassword() {
        CreateUserRequest request = new CreateUserRequest(
                "New", "Admin", "new-admin@example.ma", "InitialPassword123", Role.ADMIN, cabinet.getId()
        );

        assertThatThrownBy(() -> userService.create(request, admin.getId()))
                .isInstanceOf(UserManagementRuleException.class)
                .hasMessageContaining("ADMIN");
        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any(CharSequence.class));
    }

    @Test
    void refusesDuplicateEmailBeforeEncodingOrSaving() {
        when(cabinetRepository.findById(cabinet.getId())).thenReturn(Optional.of(cabinet));
        when(userRepository.existsByEmailIgnoreCase("amine@example.ma")).thenReturn(true);
        CreateUserRequest request = new CreateUserRequest(
                "Another", "Doctor", "AMINE@example.ma", "InitialPassword123", Role.MEDECIN, cabinet.getId()
        );

        assertThatThrownBy(() -> userService.create(request, admin.getId()))
                .isInstanceOf(DuplicateUserEmailException.class);
        verify(passwordEncoder, never()).encode(any(CharSequence.class));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updatesProfileWithoutChangingPasswordHash() {
        when(userRepository.findWithCabinetById(doctor.getId())).thenReturn(Optional.of(doctor));
        when(cabinetRepository.findById(cabinet.getId())).thenReturn(Optional.of(cabinet));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("amine.new@example.ma", doctor.getId())).thenReturn(false);
        when(userRepository.save(doctor)).thenReturn(doctor);

        UserResponse response = userService.update(
                doctor.getId(),
                new UpdateUserRequest("Amine", "Bennani", "AMINE.NEW@example.ma", Role.MEDECIN, cabinet.getId()),
                admin.getId()
        );

        assertThat(response.email()).isEqualTo("amine.new@example.ma");
        assertThat(doctor.getPasswordHash()).isEqualTo("doctor-hash");
        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    void refusesPromotingUserToAdmin() {
        when(userRepository.findWithCabinetById(doctor.getId())).thenReturn(Optional.of(doctor));
        when(cabinetRepository.findById(cabinet.getId())).thenReturn(Optional.of(cabinet));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("amine@example.ma", doctor.getId())).thenReturn(false);

        assertThatThrownBy(() -> userService.update(
                doctor.getId(),
                new UpdateUserRequest("Amine", "Bennani", "amine@example.ma", Role.ADMIN, cabinet.getId()),
                admin.getId()
        )).isInstanceOf(UserManagementRuleException.class)
                .hasMessageContaining("promotion");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void refusesSelfDeactivationAndDoesNotWriteAudit() {
        assertThatThrownBy(() -> userService.updateStatus(
                admin.getId(), new UpdateUserStatusRequest(false), admin.getId()
        )).isInstanceOf(UserManagementRuleException.class)
                .hasMessageContaining("propre compte");

        assertThat(admin.isActive()).isTrue();
        verify(auditLogRepository, never()).save(any(AuditLog.class));
    }

    @Test
    void deactivatesAnotherAdminAndAuditsTheAction() {
        User secondAdmin = new User(cabinet, "Second", "Admin", "second@example.ma", "hash", Role.ADMIN);
        when(userRepository.findWithCabinetById(secondAdmin.getId())).thenReturn(Optional.of(secondAdmin));
        when(userRepository.findActiveByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(admin, secondAdmin));
        when(userRepository.save(secondAdmin)).thenReturn(secondAdmin);

        UserResponse response = userService.updateStatus(
                secondAdmin.getId(), new UpdateUserStatusRequest(false), admin.getId()
        );

        assertThat(response.active()).isFalse();
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo(AuditAction.DEACTIVATED);
        assertThat(auditCaptor.getValue().getEntityType()).isEqualTo("USER");
    }

    @Test
    void activatesUserAndAuditsTheAction() {
        doctor.setActive(false);
        when(userRepository.findWithCabinetById(doctor.getId())).thenReturn(Optional.of(doctor));
        when(userRepository.save(doctor)).thenReturn(doctor);

        UserResponse response = userService.updateStatus(
                doctor.getId(), new UpdateUserStatusRequest(true), admin.getId()
        );

        assertThat(response.active()).isTrue();
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo(AuditAction.ACTIVATED);
    }

    @Test
    void rejectsStaleAdminAuthorityWhenActorWasDemoted() {
        User demotedActor = new User(cabinet, "Former", "Admin", "former@example.ma", "hash", Role.MEDECIN);
        when(userRepository.findWithCabinetById(demotedActor.getId())).thenReturn(Optional.of(demotedActor));

        assertThatThrownBy(() -> userService.list(
                null, null, null, UserStatus.ALL, PageRequest.of(0, 10), demotedActor.getId()
        )).isInstanceOf(AccessDeniedException.class);
    }
}
