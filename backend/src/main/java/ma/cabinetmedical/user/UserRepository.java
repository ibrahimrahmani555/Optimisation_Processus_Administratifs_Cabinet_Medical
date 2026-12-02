package ma.cabinetmedical.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Set<String> ADMIN_SORT_FIELDS = Set.of(
            "id", "firstName", "lastName", "email", "role", "active", "createdAt", "updatedAt"
    );

    @EntityGraph(attributePaths = "cabinet")
    Optional<User> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "cabinet")
    Optional<User> findWithCabinetById(UUID id);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = :role and u.active = true")
    List<User> findActiveByRoleForUpdate(@Param("role") Role role);

    default Page<User> findForAdmin(String search, Role role, UUID cabinetId, Boolean active, Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!ADMIN_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Champ de tri invalide");
            }
        }
        return findForAdminQuery(search, role, cabinetId, active, pageable);
    }

    @Query(value = """
            select u
            from User u
            join fetch u.cabinet
            where (
                :search is null
                or trim(:search) = ''
                or lower(u.firstName) like lower(concat('%', trim(:search), '%'))
                or lower(u.lastName) like lower(concat('%', trim(:search), '%'))
                or lower(u.email) like lower(concat('%', trim(:search), '%'))
            )
            and (:role is null or u.role = :role)
            and (:cabinetId is null or u.cabinet.id = :cabinetId)
            and (:active is null or u.active = :active)
            """,
            countQuery = """
                    select count(u)
                    from User u
                    where (
                        :search is null
                        or trim(:search) = ''
                        or lower(u.firstName) like lower(concat('%', trim(:search), '%'))
                        or lower(u.lastName) like lower(concat('%', trim(:search), '%'))
                        or lower(u.email) like lower(concat('%', trim(:search), '%'))
                    )
                    and (:role is null or u.role = :role)
                    and (:cabinetId is null or u.cabinet.id = :cabinetId)
                    and (:active is null or u.active = :active)
                    """)
    Page<User> findForAdminQuery(@Param("search") String search,
                                 @Param("role") Role role,
                                 @Param("cabinetId") UUID cabinetId,
                                 @Param("active") Boolean active,
                                 Pageable pageable);

    long countByRole(Role role);
    List<User> findByCreatedAtBetween(Instant from, Instant to);

    @Query("""
            select u.cabinet.id, u.role, count(u.id)
            from User u
            where u.cabinet.id in :cabinetIds
            group by u.cabinet.id, u.role
            """)
    List<Object[]> countByCabinetAndRole(@Param("cabinetIds") List<UUID> cabinetIds);
}
