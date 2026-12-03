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
    private Cabinet secondActiveCabinet;
    private User admin;
    private User doctor;
    private User secretary;
    private User inactiveUser;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        patientRepository.deleteAll();
        userRepository.deleteAll();
        cabinetRepository.deleteAll();

        activeCabinet = cabinetRepository.save(new Cabinet("Cabinet Utilisateurs"));
        secondActiveCabinet = cabinetRepository.save(new Cabinet("Cabinet Secondaire"));
        inactiveCabinet = cabinetRepository.save(new Cabinet("Cabinet Inactif"));
        inactiveCabinet.setActive(false);
        inactiveCabinet = cabinetRepository.save(inactiveCabinet);

        admin = userRepository.save(new User(
                activeCabinet, "Admin", "Global", "admin-users@test.ma",
                passwordEncoder.encode("AdminPassword123"), Role.ADMIN
        ));
        doctor = userRepository.save(new User(
                activeCabinet, "Docteur", "Bennani", "doctor-users@test.ma",
                passwordEncoder.encode("DoctorPassword123"), Role.MEDECIN
        ));
        secretary = userRepository.save(new User(
                secondActiveCabinet, "Salma", "Secrétaire", "secretary-users@test.ma",
                passwordEncoder.encode("SecretaryPassword123"), Role.SECRETAIRE
        ));
        inactiveUser = new User(
                inactiveCabinet, "Nora", "Inactive", "nora.inactive@test.ma",
                passwordEncoder.encode("InactivePassword123"), Role.MEDECIN
        );
        inactiveUser.setActive(false);
        inactiveUser = userRepository.save(inactiveUser);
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
    void searchesByFirstNameLastNameAndEmailAndCombinesFilters() throws Exception {
        assertSearchFindsDoctor("Docteur");
        assertSearchFindsDoctor("Bennani");
        assertSearchFindsDoctor("doctor-users");

        mockMvc.perform(get("/api/admin/users")
                        .param("role", "SECRETAIRE")
                        .param("cabinetId", secondActiveCabinet.getId().toString())
                        .param("status", "ACTIVE")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(secretary.getId().toString()));

        mockMvc.perform(get("/api/admin/users")
                        .param("role", "MEDECIN")
                        .param("cabinetId", inactiveCabinet.getId().toString())
                        .param("status", "INACTIVE")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(inactiveUser.getId().toString()));
    }

    @Test
    void paginatesAndSortsOnTheBackendAndReturnsEmptyPages() throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "lastName,asc")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(4))
                .andExpect(jsonPath("$.content[0].lastName").value("Bennani"));

        mockMvc.perform(get("/api/admin/users")
                        .param("search", "no-such-user")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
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
    void createsDoctorAndSecretaryAndRejectsAdminRoleAndSensitivePasswordInput() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("new-doctor@test.ma", Role.MEDECIN, activeCabinet.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEDECIN"));

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("new-secretary@test.ma", Role.SECRETAIRE, activeCabinet.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SECRETAIRE"));

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("new-admin@test.ma", Role.ADMIN, activeCabinet.getId())))
                .andExpect(status().isConflict());

        User doctorCreated = userRepository.findByEmailIgnoreCase("new-doctor@test.ma").orElseThrow();
        String oldPasswordHash = doctorCreated.getPasswordHash();
        mockMvc.perform(put("/api/admin/users/" + doctorCreated.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Test",
                                  "lastName": "Utilisateur",
                                  "email": "new-doctor@test.ma",
                                  "role": "MEDECIN",
                                  "cabinetId": "%s",
                                  "passwordHash": "attacker-controlled-hash"
                                }
                                """.formatted(activeCabinet.getId())))
                .andExpect(status().isOk());
        assertThat(userRepository.findById(doctorCreated.getId()).orElseThrow().getPasswordHash())
                .isEqualTo(oldPasswordHash);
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
    void rejectsBlankFirstNameAndLastNameAndInvalidPasswordAndRole() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Test",
                                  "lastName": " ",
                                  "email": "valid-last-name@test.ma",
                                  "password": "InitialPassword123",
                                  "role": "MEDECIN",
                                  "cabinetId": "%s"
                                }
                                """.formatted(activeCabinet.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.lastName").exists());

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("bad-password@test.ma", Role.MEDECIN, activeCabinet.getId())
                                .replace("InitialPassword123", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.password").exists());

        mockMvc.perform(post("/api/admin/users")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Test",
                                  "lastName": "Utilisateur",
                                  "email": "bad-role@test.ma",
                                  "password": "InitialPassword123",
                                  "role": "INVALID",
                                  "cabinetId": "%s"
                                }
                                """.formatted(activeCabinet.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatesUserWithItsExistingEmailAndRejectsDuplicateEmailOrMissingUser() throws Exception {
        mockMvc.perform(put("/api/admin/users/" + doctor.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserJson("doctor-users@test.ma", "Docteur", "Test", Role.MEDECIN,
                                activeCabinet.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("doctor-users@test.ma"));

        mockMvc.perform(put("/api/admin/users/" + secretary.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserJson("doctor-users@test.ma", "Salma", "Secrétaire", Role.SECRETAIRE,
                                secondActiveCabinet.getId())))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/admin/users/" + java.util.UUID.randomUUID())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserJson("unused@test.ma", "Absent", "Utilisateur", Role.MEDECIN,
                                activeCabinet.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsEditingAdminRoleAndSensitiveFields() throws Exception {
        mockMvc.perform(put("/api/admin/users/" + admin.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserJson("admin-users@test.ma", "Admin", "Global", Role.MEDECIN,
                                activeCabinet.getId())))
                .andExpect(status().isConflict());

        String adminHash = admin.getPasswordHash();
        mockMvc.perform(put("/api/admin/users/" + admin.getId())
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Admin",
                                  "lastName": "Global",
                                  "email": "admin-users@test.ma",
                                  "role": "ADMIN",
                                  "cabinetId": "%s",
                                  "passwordHash": "replacement-hash",
                                  "active": false
                                }
                                """.formatted(activeCabinet.getId())))
                .andExpect(status().isOk());
        User unchangedSensitiveFields = userRepository.findById(admin.getId()).orElseThrow();
        assertThat(unchangedSensitiveFields.getPasswordHash()).isEqualTo(adminHash);
        assertThat(unchangedSensitiveFields.isActive()).isTrue();
    }

    @Test
    void deniesUnauthenticatedNonAdminAndSelfDeactivationRequests() throws Exception {
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(token -> token.subject(doctor.getId().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_MEDECIN"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(token -> token.subject(secretary.getId().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_SECRETAIRE"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users")
                        .with(jwt().jwt(token -> token.subject(secretary.getId().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_SECRETAIRE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("blocked@test.ma", Role.MEDECIN, activeCabinet.getId())))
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
    void rejectsMissingUserRedundantStatusAndActivationInInactiveCabinet() throws Exception {
        mockMvc.perform(patch("/api/admin/users/" + java.util.UUID.randomUUID() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/admin/users/" + doctor.getId() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Le compte est déjà dans cet état"));

        mockMvc.perform(patch("/api/admin/users/" + inactiveUser.getId() + "/status")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Un utilisateur ne peut pas être activé dans un cabinet inactif"
                ));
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

    private String updateUserJson(String email, String firstName, String lastName, Role role,
                                  java.util.UUID cabinetId) {
        return """
                {
                  "firstName": "%s",
                  "lastName": "%s",
                  "email": "%s",
                  "role": "%s",
                  "cabinetId": "%s"
                }
                """.formatted(firstName, lastName, email, role.name(), cabinetId);
    }

    private void assertSearchFindsDoctor(String search) throws Exception {
        mockMvc.perform(get("/api/admin/users")
                        .param("search", search)
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(doctor.getId().toString()));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor adminJwt() {
        return jwt().jwt(token -> token.subject(admin.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
