import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getCabinets } from './cabinetApi';
import { createUser, getUser, getUsers, updateUser, updateUserStatus } from './userApi';
import type { UserListParams } from './userTypes';

export const usersQueryKey = ['admin', 'users'] as const;
export const userStatisticsQueryKey = [...usersQueryKey, 'statistics'] as const;
export const userDetailQueryKey = [...usersQueryKey, 'detail'] as const;
export const userCabinetsQueryKey = ['admin', 'users', 'cabinet-options'] as const;
export const allUserCabinetsQueryKey = ['admin', 'users', 'all-cabinet-options'] as const;
const CABINET_PAGE_SIZE = 100;

export function useUsers(params: UserListParams) {
  return useQuery({
    queryKey: [...usersQueryKey, 'list', params],
    queryFn: () => getUsers(params),
  });
}

export function useUserDetail(id: string | null) {
  return useQuery({
    queryKey: [...userDetailQueryKey, id],
    queryFn: () => {
      if (!id) throw new Error('Un identifiant utilisateur est requis.');
      return getUser(id);
    },
    enabled: Boolean(id),
  });
}

export function useUserStatistics() {
  return useQuery({
    queryKey: userStatisticsQueryKey,
    queryFn: async () => {
      const countParams = { page: 0, size: 1 };
      const [active, inactive, doctors, secretaries, activeAdmins] = await Promise.all([
        getUsers({ ...countParams, status: 'ACTIVE' }),
        getUsers({ ...countParams, status: 'INACTIVE' }),
        getUsers({ ...countParams, role: 'MEDECIN' }),
        getUsers({ ...countParams, role: 'SECRETAIRE' }),
        getUsers({ ...countParams, role: 'ADMIN', status: 'ACTIVE' }),
      ]);

      return {
        total: active.totalElements + inactive.totalElements,
        doctors: doctors.totalElements,
        secretaries: secretaries.totalElements,
        active: active.totalElements,
        inactive: inactive.totalElements,
        activeAdmins: activeAdmins.totalElements,
      };
    },
  });
}

export function useUserCabinets() {
  return useQuery({
    queryKey: userCabinetsQueryKey,
    queryFn: () => getCabinets({
      page: 0,
      size: CABINET_PAGE_SIZE,
      search: '',
      status: 'ALL',
      sort: 'name,asc',
    }),
    staleTime: 60_000,
  });
}

export function useAllUserCabinets() {
  return useQuery({
    queryKey: allUserCabinetsQueryKey,
    queryFn: async () => {
      const params = { size: CABINET_PAGE_SIZE, search: '', status: 'ALL' as const, sort: 'name,asc' };
      const firstPage = await getCabinets({ ...params, page: 0 });
      if (firstPage.totalPages <= 1) return firstPage.content;

      const remainingPages = await Promise.all(
        Array.from({ length: firstPage.totalPages - 1 }, (_, index) =>
          getCabinets({ ...params, page: index + 1 }),
        ),
      );
      return [firstPage.content, ...remainingPages.map((page) => page.content)].flat();
    },
    staleTime: 60_000,
  });
}

export function useUserMutations() {
  const queryClient = useQueryClient();
  const invalidateRelatedQueries = () => {
    queryClient.invalidateQueries({ queryKey: usersQueryKey });
    queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] });
  };

  return {
    create: useMutation({ mutationFn: createUser, onSuccess: invalidateRelatedQueries }),
    update: useMutation({
      mutationFn: ({ id, request }: { id: string; request: Parameters<typeof updateUser>[1] }) =>
        updateUser(id, request),
      onSuccess: invalidateRelatedQueries,
    }),
    status: useMutation({
      mutationFn: ({ id, active }: { id: string; active: boolean }) => updateUserStatus(id, { active }),
      onSuccess: invalidateRelatedQueries,
    }),
  };
}
