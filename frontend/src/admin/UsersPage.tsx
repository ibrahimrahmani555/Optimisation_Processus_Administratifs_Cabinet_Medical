import { useState, type FormEvent } from 'react';
import { Pencil, Plus, RotateCcw, Search, Users, X } from 'lucide-react';
import type { ManagedUser, UserListParams, UserStatusFilter } from './userTypes';
import { useUserCabinets, useUserStatistics, useUsers } from './userHooks';
import UserFormModal from './UserFormModal';

const PAGE_SIZE_OPTIONS = [10, 25, 50, 100];

function formatDate(value: string) {
  return new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium' }).format(new Date(value));
}

function roleLabel(role: string) {
  switch (role) {
    case 'ADMIN':
      return 'Administrateur';
    case 'MEDECIN':
      return 'Médecin';
    case 'SECRETAIRE':
      return 'Secrétaire';
    default:
      return role;
  }
}

function StatisticsCards() {
  const statistics = useUserStatistics();

  if (statistics.isError) {
    return (
      <div className="alert-error" role="alert">
        <span>!</span>
        Impossible de charger les statistiques des utilisateurs.
        <button className="inline-action" type="button" onClick={() => statistics.refetch()}>Réessayer</button>
      </div>
    );
  }

  const values = statistics.data
    ? [
        ['Total utilisateurs', statistics.data.total, ''],
        ['Médecins', statistics.data.doctors, 'success'],
        ['Secrétaires', statistics.data.secretaries, 'info'],
        ['Actifs', statistics.data.active, 'success'],
        ['Inactifs', statistics.data.inactive, 'danger'],
      ] as const
    : [
        ['Total utilisateurs', '—', ''],
        ['Médecins', '—', 'success'],
        ['Secrétaires', '—', 'info'],
        ['Actifs', '—', 'success'],
        ['Inactifs', '—', 'danger'],
      ] as const;

  return (
    <section className="users-stat-grid" aria-label="Statistiques des utilisateurs">
      {values.map(([label, value, tone]) => (
        <article className="card users-stat-card" key={label}>
          <span className={`users-stat-icon ${tone}`}><Users size={17} /></span>
          <div>
            <p>{label}</p>
            <strong aria-live="polite">{value}</strong>
          </div>
        </article>
      ))}
    </section>
  );
}

export default function UsersPage({ currentActorId }: { currentActorId: string }) {
  const [params, setParams] = useState<UserListParams>({
    page: 0,
    size: 10,
    status: 'ALL',
    sort: 'createdAt,desc',
  });
  const [searchInput, setSearchInput] = useState('');
  const [formUser, setFormUser] = useState<ManagedUser | null | undefined>(undefined);
  const [successMessage, setSuccessMessage] = useState('');
  const users = useUsers(params);
  const cabinets = useUserCabinets();

  const updateFilters = (updates: Partial<UserListParams>) => {
    setParams((current) => ({ ...current, ...updates, page: 0 }));
  };

  const submitSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    updateFilters({ search: searchInput.trim() || undefined });
  };

  const clearSearch = () => {
    setSearchInput('');
    updateFilters({ search: undefined });
  };

  const hasFilters = Boolean(
    params.search || params.role || params.cabinetId || (params.status && params.status !== 'ALL'),
  );

  return (
    <main className="users-page">
      <div className="page-heading">
        <div>
          <p>Administration</p>
          <h1>Gestion des utilisateurs</h1>
          <span className="users-description">Consultez et recherchez les comptes de tous les cabinets.</span>
        </div>
        <button
          type="button"
          className="primary users-add-button"
          onClick={() => {
            setSuccessMessage('');
            setFormUser(null);
          }}
        >
          <Plus size={15} />Ajouter un utilisateur
        </button>
      </div>

      {successMessage && <div className="alert-success users-success" role="status">{successMessage}</div>}
      <StatisticsCards />

      <section className="card users-panel" aria-label="Liste des utilisateurs">
        <div className="users-toolbar">
          <form className="users-search" onSubmit={submitSearch}>
            <Search size={15} aria-hidden="true" />
            <input
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              placeholder="Nom, prénom ou e-mail..."
              aria-label="Rechercher un utilisateur par nom, prénom ou e-mail"
            />
            {searchInput && (
              <button type="button" onClick={clearSearch} aria-label="Effacer la recherche">
                <X size={14} />
              </button>
            )}
          </form>

          <label className="users-filter">
            <span>Rôle</span>
            <select
              value={params.role || ''}
              onChange={(event) => updateFilters({ role: (event.target.value || undefined) as UserListParams['role'] })}
              aria-label="Filtrer par rôle"
            >
              <option value="">Tous les rôles</option>
              <option value="ADMIN">Administrateur</option>
              <option value="MEDECIN">Médecin</option>
              <option value="SECRETAIRE">Secrétaire</option>
            </select>
          </label>

          <label className="users-filter users-cabinet-filter">
            <span>Cabinet</span>
            <select
              value={params.cabinetId || ''}
              onChange={(event) => updateFilters({ cabinetId: event.target.value || undefined })}
              aria-label="Filtrer par cabinet"
              disabled={cabinets.isPending || cabinets.isError}
            >
              <option value="">Tous les cabinets</option>
              {cabinets.data?.content.map((cabinet) => (
                <option key={cabinet.id} value={cabinet.id}>
                  {cabinet.name}{cabinet.active ? '' : ' (inactif)'}
                </option>
              ))}
            </select>
          </label>

          <label className="users-filter">
            <span>Statut</span>
            <select
              value={params.status || 'ALL'}
              onChange={(event) => updateFilters({ status: event.target.value as UserStatusFilter })}
              aria-label="Filtrer par statut"
            >
              <option value="ALL">Tous les statuts</option>
              <option value="ACTIVE">Actifs</option>
              <option value="INACTIVE">Inactifs</option>
            </select>
          </label>

          <button
            type="button"
            className="users-refresh"
            onClick={() => users.refetch()}
            disabled={users.isFetching}
            aria-label="Actualiser la liste"
            title="Actualiser"
          >
            <RotateCcw size={15} />
          </button>
        </div>

        {cabinets.isError && (
          <div className="users-inline-error" role="alert">
            Impossible de charger la liste des cabinets pour le filtre.
            <button type="button" className="inline-action" onClick={() => cabinets.refetch()}>Réessayer</button>
          </div>
        )}

        {users.isPending && <div className="users-state" role="status">Chargement des utilisateurs...</div>}
        {users.isError && (
          <div className="users-state users-state-error" role="alert">
            <p>Impossible de charger les utilisateurs.</p>
            <button type="button" className="inline-action" onClick={() => users.refetch()}>Réessayer</button>
          </div>
        )}
        {users.data && (
          <>
            <div className="users-table-wrap">
              <table className="users-table">
                <thead>
                  <tr>
                    <th>Utilisateur</th>
                    <th>E-mail</th>
                    <th>Rôle</th>
                    <th>Cabinet</th>
                    <th>Statut</th>
                    <th>Date de création</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {users.data.content.map((user) => {
                    const initials = `${user.firstName[0] || ''}${user.lastName[0] || ''}`.toUpperCase();
                    return (
                      <tr key={user.id}>
                        <td>
                          <div className="users-person-cell">
                            <span className="users-avatar" aria-hidden="true">{initials}</span>
                            <strong>{user.firstName} {user.lastName}</strong>
                          </div>
                        </td>
                        <td>{user.email}</td>
                        <td>
                          <span className={`status-badge ${user.role === 'ADMIN' ? 'info' : 'success'}`}>
                            {roleLabel(user.role)}
                          </span>
                        </td>
                        <td>
                          <span className="users-cabinet-name">{user.cabinetName}</span>
                          {!user.cabinetActive && <span className="users-cabinet-inactive">Cabinet inactif</span>}
                        </td>
                        <td>
                          <span className={`status-badge ${user.active ? 'success' : 'danger'}`}>
                            {user.active ? 'Actif' : 'Inactif'}
                          </span>
                        </td>
                        <td>{formatDate(user.createdAt)}</td>
                        <td>
                          <div className="user-actions">
                            <button
                              type="button"
                              aria-label={`Modifier ${user.firstName} ${user.lastName}`}
                              title="Modifier"
                              onClick={() => {
                                setSuccessMessage('');
                                setFormUser(user);
                              }}
                            >
                              <Pencil size={14} />
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                  {users.data.content.length === 0 && (
                    <tr>
                      <td colSpan={7}>
                        <div className="users-empty">
                          {hasFilters
                            ? 'Aucun utilisateur ne correspond aux critères sélectionnés.'
                            : 'Aucun utilisateur enregistré.'}
                        </div>
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            <div className="users-pagination">
              <span>
                {users.data.totalElements} utilisateur{users.data.totalElements === 1 ? '' : 's'}
                {hasFilters ? ' correspondant aux filtres' : ''}
              </span>
              <div className="users-pagination-controls">
                <label>
                  <span>Par page</span>
                  <select
                    value={params.size ?? 10}
                    onChange={(event) => updateFilters({ size: Number(event.target.value) })}
                    aria-label="Nombre d'utilisateurs par page"
                  >
                    {PAGE_SIZE_OPTIONS.map((size) => <option key={size} value={size}>{size}</option>)}
                  </select>
                </label>
                {users.data.totalPages > 0 && (
                  <>
                    <span>Page {users.data.page + 1} / {users.data.totalPages}</span>
                    <button
                      type="button"
                      className="secondary"
                      disabled={users.data.page === 0}
                      onClick={() => setParams((current) => ({ ...current, page: Math.max(0, (current.page ?? 0) - 1) }))}
                    >
                      Précédent
                    </button>
                    <button
                      type="button"
                      className="secondary"
                      disabled={users.data.page + 1 >= users.data.totalPages}
                      onClick={() => setParams((current) => ({ ...current, page: (current.page ?? 0) + 1 }))}
                    >
                      Suivant
                    </button>
                  </>
                )}
              </div>
            </div>
          </>
        )}
      </section>

      {formUser !== undefined && (
        <UserFormModal
          user={formUser}
          currentActorId={currentActorId}
          onClose={() => setFormUser(undefined)}
          onSaved={(action) => {
            setSuccessMessage(action === 'created'
              ? 'Utilisateur créé avec succès.'
              : 'Utilisateur modifié avec succès.');
            setFormUser(undefined);
          }}
        />
      )}
    </main>
  );
}
