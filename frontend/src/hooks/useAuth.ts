import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { login, logout, me, register } from "@/api/auth.ts";
import { queryKeys } from "@/api/queryKeys.ts";

export function useMe() {
    return useQuery({
        queryKey: queryKeys.auth.me(),
        queryFn: me,
    });
}

export function useLogin() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: ({ email, password }: { email: string; password: string }) => login(email, password),
        onSuccess: (user) => {
            queryClient.setQueryData(queryKeys.auth.me(), user);
        },
    });
}

export function useRegister() {
    return useMutation({
        mutationFn: ({ email, password }: { email: string; password: string }) => register(email, password),
    });
}

export function useLogout() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: logout,
        onSettled: () => {
            queryClient.clear();
        },
    });
}
