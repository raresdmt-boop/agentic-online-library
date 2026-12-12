import { request } from '@/lib/api'
import type { User } from './types'

export function getMe() {
  return request<User>('/api/users/me')
}
