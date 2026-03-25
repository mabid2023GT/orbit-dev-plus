import { create } from 'zustand'
import type { Ticket } from '../types/ticket'

interface TicketState {
  tickets: Ticket[]
  loading: boolean
  setTickets: (tickets: Ticket[]) => void
  setLoading: (loading: boolean) => void
}

export const useTicketStore = create<TicketState>((set) => ({
  tickets: [],
  loading: false,
  setTickets: (tickets) => set({ tickets }),
  setLoading: (loading) => set({ loading }),
}))
