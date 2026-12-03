import { useQuery } from '@tanstack/react-query';
import { getCabinets } from './cabinetApi';
import { getUsers } from './userApi';
import type { UserListParams } from './userTypes';

export const usersQueryKey = ['admin', 'users'] as const;
export const userStatisticsQueryKey = [...usersQueryKey, 'statistics'] as const;
export const userCabinetsQueryKey = ['admin', 'users', 'cabinet-options'] as const;

export function useUsers(params: UserListParams) {
  return useQuery({
    queryKey: [...usersQueryKey, 'list', params],
    queryFn: () => getUsers(params),
  });
}

export function useUserStatistics() {
  return useQuery({
    queryKey: userStatisticsQueryKey,
    queryFn: async () => {
      const countParams = { page: 0, size: 1 };
      const [active, inactive, doctors, secretaries] = await Promise.all([
        getUsers({ ...countParams, status: 'ACTIVE' }),
        getUsers({ ...countParams, status: 'INACTIVE' }),
        getUsers({ ...countParams, role: 'MEDECIN' }),
        getUsers({ ...countParams, role: 'SECRETAIRE' }),
      ]);

      return {
        total: active.totalElements + inactive.totalElements,
        doctors: doctors.totalElements,
        secretaries: secretaries.totalElements,
        active: active.totalElements,
        inactive: inactive.totalElements,
      };
    },
  });
}

export function useUserCabinets() {
  return useQuery({
    queryKey: userCabinetsQueryKey,
    queryFn: () => getCabinets({
      page: 0,
      size: 100,
      search: '',
      status: 'ALL',
      sort: 'name,asc',
    }),
    staleTime: 60_000,
  });
}
