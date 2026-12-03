import { X } from 'lucide-react';
import { useUserDetail } from './userHooks';

interface UserDetailsModalProps {
  userId: string;
  onClose: () => void;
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

function formatDate(value: string) {
  return new Intl.DateTimeFormat('fr-FR', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value));
}

export default function UserDetailsModal({ userId, onClose }: UserDetailsModalProps) {
  const detail = useUserDetail(userId);
  const user = detail.data;

  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => event.target === event.currentTarget && onClose()}
    >
      <section className="cabinet-modal user-detail-modal" role="dialog" aria-modal="true" aria-labelledby="user-detail-title">
        <div className="modal-heading">
          <div>
            <p>Détail du compte</p>
            <h2 id="user-detail-title">
              {user ? `${user.firstName} ${user.lastName}` : 'Détails utilisateur'}
            </h2>
          </div>
          <button type="button" className="modal-close" onClick={onClose} aria-label="Fermer">
            <X size={17} />
          </button>
        </div>

        {detail.isPending && <div className="users-state" role="status">Chargement des détails...</div>}
        {detail.isError && (
          <div className="users-state users-state-error" role="alert">
            <p>Impossible de charger les détails de cet utilisateur.</p>
            <button type="button" className="inline-action" onClick={() => detail.refetch()}>Réessayer</button>
          </div>
        )}
        {user && (
          <>
            <dl className="cabinet-details user-detail-list">
              <div><dt>Prénom</dt><dd>{user.firstName}</dd></div>
              <div><dt>Nom</dt><dd>{user.lastName}</dd></div>
              <div><dt>E-mail</dt><dd>{user.email}</dd></div>
              <div><dt>Rôle</dt><dd>{roleLabel(user.role)}</dd></div>
              <div>
                <dt>Cabinet</dt>
                <dd>
                  {user.cabinetName}
                  {!user.cabinetActive && <span className="users-cabinet-inactive">Cabinet inactif</span>}
                </dd>
              </div>
              <div>
                <dt>Statut</dt>
                <dd>
                  <span className={`status-badge ${user.active ? 'success' : 'danger'}`}>
                    {user.active ? 'Actif' : 'Inactif'}
                  </span>
                </dd>
              </div>
              <div><dt>Date de création</dt><dd>{formatDate(user.createdAt)}</dd></div>
              <div><dt>Dernière modification</dt><dd>{formatDate(user.updatedAt)}</dd></div>
            </dl>
            <div className="modal-actions">
              <button type="button" className="secondary" onClick={onClose}>Fermer</button>
            </div>
          </>
        )}
      </section>
    </div>
  );
}
