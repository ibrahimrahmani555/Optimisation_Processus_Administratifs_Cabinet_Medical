package ma.cabinetmedical.user;

import ma.cabinetmedical.audit.AuditAction;
import ma.cabinetmedical.audit.AuditLogRepository;
import ma.cabinetmedical.cabinet.Cabinet;
import ma.cabinetmedical.cabinet.CabinetRepository;
import ma.cabinetmedical.patient.PatientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserControllerIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired CabinetRepository cabinetRepository;
    @Autowired PatientRepository patientRepository;
    @Autowired AuditLogRepository auditLogRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private Cabinet activeCabinet;
    private Cabinet inactiveCabinet;
    private User admin;
    private User doctor;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        patientRepository.deleteAll();
        userRepository.deleteAll();
        cabinetRepository.deleteAll();

        activeCabinet = cabinetRepository.save(new Cabinet("Cabinet Utilisateurs"));
        inactiveCabinet = cabinetRepository.save(new Cabinet("Cabinet Inactif"));
        inactiveCabinet.setActive(false);
        inactiveCabinet = cabinetRepository.save(inactiveCabinet);

        admin = userRepository.save(new User(
                activeCabinet, "Admin", "Global", "admin-users@test.ma",
                passwordEncoder.encode("AdminPassword123"), Role.ADMIN
        ));
        doctor = userRepository.save(new User(
                activeCabinet, "Docteur", "Test", "doctor-users@test.ma",
                passwordEncoder.encode("DoctorPassword123"), Role.MEDECIN
        ));
    }

    @Test
    void listsAndGetsUsersAcrossAdminEndpointsWithoutExposingPasswordHash() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .param("page", "0")
                        .param("size", "10")
                        .param("search", "docteur")
                        .param("role", "MEDECIN")
                        .param("cabinetId", activeCabinet.getId().toString())
                        .param("status", "ACTIVE")
                        .param("sort", "lastName,asc")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].email").value("doctor-users@test.ma"))
                .andExpect(jsonPath("$.content[0].cabinetName").value("Cabinet Utilisateurs"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist());

        mockMvc.perform(get("/api/admin/users/" + doctor.getId()).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(doctor.getId().toString()))
                .andExpect(jsonPath("$.cabinetActive").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void createsUpdatesAndChangesStatusWithAudit() throws Exception {
        String createJson = """
                {
                  "firstName": "Sara",
                  "lastName": "Secrétaire",
                  "email": "sara-users@test.ma",
                  "password": "InitialPassword123",
                  "role": "SECRETAIRE",
                  "cabinetId": "%s"
                }
                """.formatted(activeCabinet.getId());

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sara-users@test.ma"))
                .andExpect(jsonPath("$.role").value("SECRETAIRE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User created = userRepository.findByEmailIgnoreCase("sara-users@test.ma").orElseThrow();
        assertThat(created.getPasswordHash()).isNotEqualTo("InitialPassword123");
        assertThat(passwordEncoder.matches("InitialPassword123", created.getPasswordHash())).isTrue();

        String updateJson = """
                {
                  "firstName": "Sara",
                  "lastName": "El Fassi",
                  "email": "sara.updated@test.ma",
                  "role": "SECRETAIRE",
                  "cabinetId": "%s"
                }
                """.formatted(activeCabinet.getId());
        mockMvc.perform(put("/api/admin/users/" + created.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("El Fassi"))
                .andExpect(jsonPath("$.email").value("sara.updated@test.ma"));

        mockMvc.perform(patch("/api/admin/users/" + created.getId() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(patch("/api/admin/users/" + created.getId() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        assertThat(auditLogRepository.findAll())
                .extracting(log -> log.getAction())
                .contains(AuditAction.CREATED, AuditAction.UPDATED, AuditAction.DEACTIVATED, AuditAction.ACTIVATED);
    }

    @Test
    void mapsValidationAndBusinessErrorsThroughApiExceptionHandler() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": " ",
                                  "lastName": "Test",
                                  "email": "invalid",
                                  "password": "short",
                                  "role": "MEDECIN",
                                  "cabinetId": "%s"
                                }
                                """.formatted(activeCabinet.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.firstName").exists())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists());

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("doctor-users@test.ma", Role.MEDECIN, activeCabinet.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cette adresse e-mail est déjà utilisée"));

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("missing-cabinet@test.ma", Role.MEDECIN, java.util.UUID.randomUUID())))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("inactive-cabinet@test.ma", Role.MEDECIN, inactiveCabinet.getId())))
                .andExpect(status().isConflict());
    }

    @Test
    void deniesUnauthenticatedNonAdminAndSelfDeactivationRequests() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(token -> token.subject(doctor.getId().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_MEDECIN"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/users/" + admin.getId() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Un administrateur ne peut pas désactiver son propre compte"));
    }

    @Test
    void deniesAdminJwtAfterItsDatabaseRoleHasBeenRevoked() throws Exception {
        admin.updateProfile(
                activeCabinet,
                admin.getFirstName(),
                admin.getLastName(),
                admin.getEmail(),
                Role.MEDECIN
        );
        userRepository.save(admin);

        mockMvc.perform(get("/api/admin/users").with(adminJwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsUnsafeSortAndInvalidUserId() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .param("sort", "passwordHash,asc")
                        .with(adminJwt()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/users/not-a-uuid").with(adminJwt()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/users/" + java.util.UUID.randomUUID()).with(adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Utilisateur introuvable"));
    }

    private String createUserJson(String email, Role role, java.util.UUID cabinetId) {
        return """
                {
                  "firstName": "Test",
                  "lastName": "Utilisateur",
                  "email": "%s",
                  "password": "InitialPassword123",
                  "role": "%s",
                  "cabinetId": "%s"
                }
                """.formatted(email, role.name(), cabinetId);
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor adminJwt() {
        return jwt().jwt(token -> token.subject(admin.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
