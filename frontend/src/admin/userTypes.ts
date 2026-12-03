import type { UserRole } from '../auth';

export type AssignableUserRole = Exclude<UserRole, 'ADMIN'>;
export type UserStatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

export interface ManagedUser {
  id: string;
  firstName: string;
  lastName: string;
  email: string;
  role: UserRole;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  cabinetId: string;
  cabinetName: string;
  cabinetActive: boolean;
}

export interface UserPage {
  content: ManagedUser[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UserListParams {
  page?: number;
  size?: number;
  search?: string;
  role?: UserRole;
  cabinetId?: string;
  status?: UserStatusFilter;
  sort?: string;
}

export interface CreateUserRequest {
  firstName: string;
  lastName: string;
  email: string;
  password: string;
  role: AssignableUserRole;
  cabinetId: string;
}

export interface UpdateUserRequest {
  firstName: string;
  lastName: string;
  email: string;
  role: UserRole;
  cabinetId: string;
}

export interface UpdateUserStatusRequest {
  active: boolean;
}
