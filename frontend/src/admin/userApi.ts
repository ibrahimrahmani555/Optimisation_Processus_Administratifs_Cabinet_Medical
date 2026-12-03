import { apiRequest } from '../auth';
import type {
  CreateUserRequest,
  ManagedUser,
  UpdateUserRequest,
  UpdateUserStatusRequest,
  UserListParams,
  UserPage,
} from './userTypes';

const USERS_PATH = '/admin/users';

export function getUsers(params: UserListParams = {}): Promise<UserPage> {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 10),
    status: params.status ?? 'ALL',
    sort: params.sort ?? 'createdAt,desc',
  });
  if (params.search?.trim()) query.set('search', params.search.trim());
  if (params.role) query.set('role', params.role);
  if (params.cabinetId) query.set('cabinetId', params.cabinetId);

  return apiRequest<UserPage>(`${USERS_PATH}?${query.toString()}`);
}

export function getUser(id: string): Promise<ManagedUser> {
  return apiRequest<ManagedUser>(`${USERS_PATH}/${encodeURIComponent(id)}`);
}

export function createUser(request: CreateUserRequest): Promise<ManagedUser> {
  return apiRequest<ManagedUser>(USERS_PATH, {
    method: 'POST',
    body: JSON.stringify(request),
  });
}

export function updateUser(id: string, request: UpdateUserRequest): Promise<ManagedUser> {
  return apiRequest<ManagedUser>(`${USERS_PATH}/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: JSON.stringify(request),
  });
}

export function updateUserStatus(
  id: string,
  request: UpdateUserStatusRequest,
): Promise<ManagedUser> {
  return apiRequest<ManagedUser>(`${USERS_PATH}/${encodeURIComponent(id)}/status`, {
    method: 'PATCH',
    body: JSON.stringify(request),
  });
}
