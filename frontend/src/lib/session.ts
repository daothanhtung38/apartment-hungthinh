import { create } from 'zustand'
import type { Me, Tokens } from './types'
const refreshKey = 'hungthinh.refresh-token'
interface Session {
  accessToken: string | null
  refreshToken: string | null
  me: Me | null
  epoch: number
  setTokens: (tokens: Tokens) => void
  setMe: (me: Me) => void
  clear: () => void
}
export const useSession = create<Session>((set) => ({
  accessToken: null,
  refreshToken: sessionStorage.getItem(refreshKey),
  me: null,
  epoch: 0,
  setTokens: (tokens) => {
    sessionStorage.setItem(refreshKey, tokens.refreshToken)
    set({ accessToken: tokens.accessToken, refreshToken: tokens.refreshToken })
  },
  setMe: (me) => set({ me }),
  clear: () => {
    sessionStorage.removeItem(refreshKey)
    set((s) => ({ accessToken: null, refreshToken: null, me: null, epoch: s.epoch + 1 }))
  },
}))
export const useWorkspace = create<{ apartmentId: string; setApartmentId: (id: string) => void }>(
  (set) => ({ apartmentId: '', setApartmentId: (apartmentId) => set({ apartmentId }) }),
)
