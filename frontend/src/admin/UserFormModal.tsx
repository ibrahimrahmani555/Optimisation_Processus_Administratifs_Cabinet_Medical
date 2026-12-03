import { useState, type FormEvent } from 'react';
import { X } from 'lucide-react';
import type { UserRole } from '../auth';
import type { ManagedUser } from './userTypes';
import { useAllUserCabinets, useUserMutations } from './userHooks';

type UserFormField = 'firstName' | 'lastName' | 'email' | 'role' | 'cabinetId' | 'password';
type UserFormErrors = Partial<Record<UserFormField, string>>;

interface UserFormModalProps {
  user: ManagedUser | null;
  currentActorId: string;
  onClose: () => void;
  onSaved: (action: 'created' | 'updated') => void;
}

function isValidEmail(email: string) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

export default function UserFormModal({ user, currentActorId, onClose, onSaved }: UserFormModalProps) {
  const [firstName, setFirstName] = useState(user?.firstName ?? '');
  const [lastName, setLastName] = useState(user?.lastName ?? '');
  const [email, setEmail] = useState(user?.email ?? '');
  const [role, setRole] = useState<UserRole>(user?.role ?? 'MEDECIN');
  const [cabinetId, setCabinetId] = useState(user?.cabinetId ?? '');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<UserFormErrors>({});

  const cabinets = useAllUserCabinets();
  const mutations = useUserMutations();
  const pending = mutations.create.isPending || mutations.update.isPending;
  const mutationError = mutations.create.error || mutations.update.error;
  const errorMessage = mutationError instanceof Error
    ? mutationError.message
    : 'Impossible d’enregistrer cet utilisateur.';
  const isEditing = user !== null;
  const isEditingSelf = user?.id === currentActorId;
  const cabinetOptions = cabinets.data ?? [];
  const currentCabinetMissing = user && !cabinetOptions.some((cabinet) => cabinet.id === user.cabinetId);
  const canSubmit = !pending && !cabinets.isPending && !cabinets.isError && cabinetOptions.length > 0;

  const resetMutationErrors = () => {
    mutations.create.reset();
    mutations.update.reset();
  };

  const updateField = (field: UserFormField, update: () => void) => {
    update();
    setErrors((current) => ({ ...current, [field]: undefined }));
    resetMutationErrors();
  };

  const validate = (): UserFormErrors => {
    const nextErrors: UserFormErrors = {};
    const normalizedFirstName = firstName.trim();
    const normalizedLastName = lastName.trim();
    const normalizedEmail = email.trim();

    if (!normalizedFirstName) nextErrors.firstName = 'Le prénom est obligatoire.';
    else if (normalizedFirstName.length > 80) nextErrors.firstName = 'Le prénom ne doit pas dépasser 80 caractères.';

    if (!normalizedLastName) nextErrors.lastName = 'Le nom est obligatoire.';
    else if (normalizedLastName.length > 80) nextErrors.lastName = 'Le nom ne doit pas dépasser 80 caractères.';

    if (!normalizedEmail) nextErrors.email = 'L’adresse e-mail est obligatoire.';
    else if (normalizedEmail.length > 190) nextErrors.email = 'L’adresse e-mail ne doit pas dépasser 190 caractères.';
    else if (!isValidEmail(normalizedEmail)) nextErrors.email = 'Saisissez une adresse e-mail valide.';

    if (!role) nextErrors.role = 'Le rôle est obligatoire.';
    if (!cabinetId) nextErrors.cabinetId = 'Le cabinet est obligatoire.';

    if (!isEditing) {
      if (role === 'ADMIN') nextErrors.role = 'Le rôle Administrateur ne peut pas être attribué ici.';
      if (password.length < 12 || password.length > 200) {
        nextErrors.password = 'Le mot de passe doit contenir entre 12 et 200 caractères.';
      }
    }

    return nextErrors;
  };

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    resetMutationErrors();
    const nextErrors = validate();
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    const commonRequest = {
      firstName: firstName.trim(),
      lastName: lastName.trim(),
      email: email.trim(),
      role,
      cabinetId,
    };

    if (user) {
      mutations.update.mutate(
        { id: user.id, request: commonRequest },
        { onSuccess: () => onSaved('updated') },
      );
      return;
    }

    if (role === 'ADMIN') return;
    mutations.create.mutate(
      { ...commonRequest, password, role },
      { onSuccess: () => onSaved('created') },
    );
  };

  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => event.target === event.currentTarget && !pending && onClose()}
    >
      <section className="cabinet-modal user-form-modal" role="dialog" aria-modal="true" aria-labelledby="user-form-title">
        <div className="modal-heading">
          <div>
            <p>Gestion des utilisateurs</p>
            <h2 id="user-form-title">{isEditing ? 'Modifier un utilisateur' : 'Ajouter un utilisateur'}</h2>
          </div>
          <button type="button" className="modal-close" onClick={onClose} disabled={pending} aria-label="Fermer">
            <X size={17} />
          </button>
        </div>

        <form onSubmit={submit} noValidate>
          <div className="user-form-grid">
            <label className="cabinet-field">
              <span>Prénom</span>
              <input
                autoComplete="given-name"
                value={firstName}
                onChange={(event) => updateField('firstName', () => setFirstName(event.target.value))}
                maxLength={80}
                required
                aria-invalid={Boolean(errors.firstName)}
                aria-describedby={errors.firstName ? 'user-first-name-error' : undefined}
                disabled={pending}
              />
              {errors.firstName && <small id="user-first-name-error" className="user-field-error">{errors.firstName}</small>}
            </label>

            <label className="cabinet-field">
              <span>Nom</span>
              <input
                autoComplete="family-name"
                value={lastName}
                onChange={(event) => updateField('lastName', () => setLastName(event.target.value))}
                maxLength={80}
                required
                aria-invalid={Boolean(errors.lastName)}
                aria-describedby={errors.lastName ? 'user-last-name-error' : undefined}
                disabled={pending}
              />
              {errors.lastName && <small id="user-last-name-error" className="user-field-error">{errors.lastName}</small>}
            </label>

            <label className="cabinet-field">
              <span>E-mail</span>
              <input
                type="email"
                autoComplete="email"
                value={email}
                onChange={(event) => updateField('email', () => setEmail(event.target.value))}
                maxLength={190}
                required
                aria-invalid={Boolean(errors.email)}
                aria-describedby={errors.email ? 'user-email-error' : undefined}
                disabled={pending}
              />
              {errors.email && <small id="user-email-error" className="user-field-error">{errors.email}</small>}
            </label>

            <label className="cabinet-field">
              <span>Rôle</span>
              <select
                value={role}
                onChange={(event) => updateField('role', () => setRole(event.target.value as UserRole))}
                disabled={pending || user?.role === 'ADMIN'}
                required
                aria-invalid={Boolean(errors.role)}
                aria-describedby={errors.role ? 'user-role-error' : undefined}
              >
                {user?.role === 'ADMIN' && <option value="ADMIN">Administrateur</option>}
                <option value="MEDECIN">Médecin</option>
                <option value="SECRETAIRE">Secrétaire</option>
              </select>
              {user?.role === 'ADMIN' && <small className="user-field-hint">Le rôle Administrateur ne peut pas être modifié ici.</small>}
              {errors.role && <small id="user-role-error" className="user-field-error">{errors.role}</small>}
            </label>

            <label className="cabinet-field user-form-wide">
              <span>Cabinet</span>
              <select
                value={cabinetId}
                onChange={(event) => updateField('cabinetId', () => setCabinetId(event.target.value))}
                disabled={pending || cabinets.isPending || cabinets.isError || isEditingSelf}
                required
                aria-invalid={Boolean(errors.cabinetId)}
                aria-describedby={errors.cabinetId ? 'user-cabinet-error' : undefined}
              >
                <option value="">Sélectionner un cabinet</option>
                {currentCabinetMissing && user && (
                  <option value={user.cabinetId} disabled={!user.cabinetActive}>
                    {user.cabinetName}{user.cabinetActive ? '' : ' (inactif, cabinet actuel)'}
                  </option>
                )}
                {cabinetOptions.map((cabinet) => (
                  <option
                    key={cabinet.id}
                    value={cabinet.id}
                    disabled={!cabinet.active && cabinet.id !== user?.cabinetId}
                  >
                    {cabinet.name}{cabinet.active ? '' : ' (inactif)'}
                  </option>
                ))}
              </select>
              {isEditingSelf && <small className="user-field-hint">Vous ne pouvez pas modifier le cabinet de votre propre compte.</small>}
              {cabinets.isPending && <small className="user-field-hint">Chargement des cabinets...</small>}
              {cabinets.isError && (
                <small className="user-field-error">
                  Impossible de charger les cabinets.{' '}
                  <button type="button" className="inline-action" onClick={() => cabinets.refetch()}>Réessayer</button>
                </small>
              )}
              {errors.cabinetId && <small id="user-cabinet-error" className="user-field-error">{errors.cabinetId}</small>}
            </label>

            {!isEditing && (
              <label className="cabinet-field user-form-wide">
                <span>Mot de passe initial</span>
                <input
                  type="password"
                  autoComplete="new-password"
                  value={password}
                  onChange={(event) => updateField('password', () => setPassword(event.target.value))}
                  minLength={12}
                  maxLength={200}
                  required
                  aria-invalid={Boolean(errors.password)}
                  aria-describedby={errors.password ? 'user-password-error' : 'user-password-hint'}
                  disabled={pending}
                />
                <small id="user-password-hint" className="user-field-hint">Entre 12 et 200 caractères.</small>
                {errors.password && <small id="user-password-error" className="user-field-error">{errors.password}</small>}
              </label>
            )}
          </div>

          {mutationError && <div className="alert-error user-form-error" role="alert"><span>!</span>{errorMessage}</div>}

          <div className="modal-actions">
            <button type="button" className="secondary" onClick={onClose} disabled={pending}>Annuler</button>
            <button type="submit" className="primary" disabled={!canSubmit}>
              {pending ? 'Enregistrement...' : isEditing ? 'Enregistrer les modifications' : 'Créer l’utilisateur'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
