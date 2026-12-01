const TOKEN_KEY = 'xiangli_token'

export function getToken(): string {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function saveToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token)
}

export function removeToken() {
  localStorage.removeItem(TOKEN_KEY)
}
