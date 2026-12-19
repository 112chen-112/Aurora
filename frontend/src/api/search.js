import axios from "@/axios";

// 接口前缀
const API_PREFIX = '/search/search'

// 搜索笔记
export function searchNote(keyword, type, sort, publishTimeRange, pageNo) {
    return axios.post(`${API_PREFIX}/note`, {keyword, type, sort, publishTimeRange, pageNo})
        .then(res => ({ ...res, data: res.data?.map(n => ({ ...n, id: n.noteId ?? n.id, type: n.type ?? 0 })) }))
}

// 搜索用户
export function searchUser(keyword, pageNo) {
    return axios.post(`${API_PREFIX}/user`, {keyword, pageNo})
        .then(res => ({ ...res, data: res.data?.map(u => ({ ...u, id: u.userId ?? u.id })) }))
}


