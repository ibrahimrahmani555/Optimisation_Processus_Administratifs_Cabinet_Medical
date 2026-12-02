package ma.cabinetmedical.user;

import ma.cabinetmedical.cabinet.Cabinet;
import ma.cabinetmedical.cabinet.CabinetRepository;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
class UserRepositoryTest {
    @Autowired UserRepository userRepository;
    @Autowired CabinetRepository cabinetRepository;

    private Cabinet firstCabinet;
    private Cabinet secondCabinet;
    private User doctor;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        cabinetRepository.deleteAll();
        firstCabinet = cabinetRepository.save(new Cabinet("Cabinet Alpha"));
        secondCabinet = cabinetRepository.save(new Cabinet("Cabinet Beta"));

        doctor = userRepository.save(new User(
                firstCabinet, "Amine", "Bennani", "amine@example.ma", "encoded-password", Role.MEDECIN
        ));
        User secretary = new User(
                firstCabinet, "Sara", "El Fassi", "sara@example.ma", "encoded-password", Role.SECRETAIRE
        );
        secretary.setActive(false);
        userRepository.save(secretary);
        userRepository.save(new User(
                secondCabinet, "Nadia", "Alaoui", "nadia@example.ma", "encoded-password", Role.MEDECIN
        ));
    }

    @Test
    void searchesAcrossNamesAndEmailWithBackendPagination() {
        Page<User> firstPage = userRepository.findForAdmin(
                "example.ma", null, null, null, PageRequest.of(0, 2, Sort.by("lastName"))
        );

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(2);

        Page<User> byFirstName = userRepository.findForAdmin(
                "amine", null, null, null, PageRequest.of(0, 10)
        );
        Page<User> byLastName = userRepository.findForAdmin(
                "bennani", null, null, null, PageRequest.of(0, 10)
        );

        assertThat(byFirstName.getContent()).extracting(User::getId).containsExactly(doctor.getId());
        assertThat(byLastName.getContent()).extracting(User::getId).containsExactly(doctor.getId());
    }

    @Test
    void combinesRoleCabinetAndStatusFiltersAndLoadsCabinetWithPage() {
        Page<User> result = userRepository.findForAdmin(
                null,
                Role.MEDECIN,
                firstCabinet.getId(),
                true,
                PageRequest.of(0, 10)
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        User found = result.getContent().get(0);
        assertThat(found.getId()).isEqualTo(doctor.getId());
        assertThat(Hibernate.isInitialized(found.getCabinet())).isTrue();
        assertThat(found.getCabinet().getName()).isEqualTo("Cabinet Alpha");
    }

    @Test
    void rejectsUnapprovedSortProperties() {
        assertThatThrownBy(() -> userRepository.findForAdmin(
                null, null, null, null, PageRequest.of(0, 10, Sort.by("passwordHash"))
        )).isInstanceOf(InvalidDataAccessApiUsageException.class)
                .hasMessage("Champ de tri invalide");
    }

    @Test
    void checksEmailExistenceCaseInsensitivelyAndExcludingUserId() {
        assertThat(userRepository.existsByEmailIgnoreCase("AMINE@EXAMPLE.MA")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCaseAndIdNot("AMINE@EXAMPLE.MA", doctor.getId())).isFalse();
        assertThat(userRepository.existsByEmailIgnoreCaseAndIdNot("AMINE@EXAMPLE.MA", UUID.randomUUID())).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("missing@example.ma")).isFalse();
    }
}
