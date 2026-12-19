import axios from "axios";
import { message } from "@/utils/message";
import { useUserStore } from "@/stores/user";

// 创建 Axios 实例
const instance = axios.create({
    baseURL: '/api',
    timeout: 15000, // 请求超时时间
});



// 添加请求拦截器
instance.interceptors.request.use(function (config) {
    const token = useUserStore().token
    if (token) config.headers.Authorization = 'Bearer ' + token
    return config;
}, function (error) {
    // 对请求错误做些什么
    return Promise.reject(error);
});

// 添加响应拦截器
instance.interceptors.response.use(function (response) {
    // 2xx 范围内的状态码都会触发该函数。
    // 对响应数据做点什么
    return response.data;
}, function (error) {
    
    // 超出 2xx 范围的状态码都会触发该函数。
    // 对响应错误做点什么
    const status = error.response?.status

    if (status === 401) {
        message.show('请先登录');
        
        // 获取 store 实例并清除登录状态
        const userStore = useUserStore();
        userStore.logout();
    } else {
        // 显示错误信息
        const msg = error.response?.data?.message || '请求失败';
        message.show(msg);
    }
    
    return Promise.reject(error);
});

// 暴露出去
export default instance;
