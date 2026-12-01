import http from './http'
import type {
  Blog,
  BlogComments,
  Result,
  ScrollResult,
  Shop,
  ShopType,
  UserDTO,
  UserInfo,
  Voucher,
} from './types'

function get<T>(url: string, params?: Record<string, unknown>) {
  return http.get(url, { params }) as unknown as Promise<Result<T>>
}

function post<T>(url: string, data?: unknown) {
  return http.post(url, data) as unknown as Promise<Result<T>>
}

function put<T>(url: string, data?: unknown) {
  return http.put(url, data) as unknown as Promise<Result<T>>
}

export const shopApi = {
  types: () => get<ShopType[]>('/shop-type/list'),
  detail: (id: number | string) => get<Shop>(`/shop/${id}`),
  byType: (p: { typeId: number; current?: number; x?: number; y?: number }) => get<Shop[]>('/shop/of/type', p),
  byName: (p: { name?: string; current?: number }) => get<Shop[]>('/shop/of/name', p),
}

export const voucherApi = {
  ofShop: (shopId: number | string) => get<Voucher[]>(`/voucher/list/${shopId}`),
}

export const seckillApi = {
  create: (voucherId: number | string) => post<number>(`/voucher-order/seckill/${voucherId}`),
}

export const blogApi = {
  hot: (current = 1) => get<Blog[]>('/blog/hot', { current }),
  detail: (id: number | string) => get<Blog>(`/blog/${id}`),
  like: (id: number | string) => put<void>(`/blog/like/${id}`),
  likes: (id: number | string) => get<UserDTO[]>(`/blog/likes/${id}`),
  ofMe: (current = 1) => get<Blog[]>('/blog/of/me', { current }),
  ofUser: (id: number | string, current = 1) => get<Blog[]>('/blog/of/user', { id, current }),
  ofFollow: (lastId: number, offset = 0) => get<ScrollResult<Blog>>('/blog/of/follow', { lastId, offset }),
  save: (body: { title: string; content: string; images?: string; shopId?: number }) => post<number>('/blog', body),
  comments: (blogId: number | string) => get<BlogComments[]>(`/blog-comments/${blogId}`),
  addComment: (body: { blogId: number; content: string; parentId?: number; answerId?: number }) =>
    post<void>('/blog-comments', body),
}

export const userApi = {
  // 注意：后端是 @RequestParam("phone")，这里要拼在 query 上，且传的是邮箱
  // 账号字段叫 phone，实际兼容邮箱与手机号；手机号走模拟短信通道时会把验证码带回
  sendCode: (account: string) => post<string | void>(`/user/code?phone=${encodeURIComponent(account)}`),
  login: (account: string, code: string) => post<string>('/user/login', { phone: account, code }),
  me: () => get<UserDTO>('/user/me'),
  logout: () => post<void>('/user/logout'),
  info: (id: number | string) => get<UserInfo>(`/user/info/${id}`),
  profile: (id: number | string) => get<UserDTO>(`/user/${id}`),
  sign: () => post<void>('/user/sign'),
  signCount: () => get<number>('/user/sign/count'),
  uv: () => get<number>('/user/uv'),
  // 只更新传上来的字段；返回更新后的 UserDTO
  updateProfile: (body: { nickName?: string; icon?: string; city?: string; introduce?: string }) =>
    put<UserDTO>('/user/profile', body),
}

export const followApi = {
  toggle: (id: number | string, isFollow: boolean) => put<void>(`/follow/${id}/${isFollow}`),
  isFollow: (id: number | string) => get<boolean>(`/follow/or/not/${id}`),
  commons: (id: number | string) => get<UserDTO[]>(`/follow/common/${id}`),
  // type: followee=TA关注的人（默认），fans=关注TA的人
  list: (id: number | string, type: 'followee' | 'fans' = 'followee', current = 1) =>
    get<UserDTO[]>(`/follow/list/${id}`, { type, current }),
}

export const uploadApi = {
  image: (file: File) => {
    const fd = new FormData()
    fd.append('file', file)
    return post<string>('/upload/blog', fd)
  },
  avatar: (file: File) => {
    const fd = new FormData()
    fd.append('file', file)
    return post<string>('/upload/avatar', fd)
  },
}
