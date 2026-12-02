import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

export const useAuthStore = create(
  persist(
    (set) => ({
      accessToken: null,
      expiresAt: null,
      user: null,
      setSession: (auth) => set({
        accessToken: auth.accessToken,
        expiresAt: Date.now() + auth.expiresIn * 1000,
        user: auth.user,
      }),
      logout: () => set({ accessToken: null, expiresAt: null, user: null }),
    }),
    {
      name: 'parcelpath-auth',
      storage: createJSONStorage(() => sessionStorage),
      partialize: ({ accessToken, expiresAt, user }) => ({ accessToken, expiresAt, user }),
    },
  ),
)
