--脚本用于：取关时查找是否关注过要取关的用户，并进行缓存的更新
local key = KEYS[1]
local unfollowUserId = ARGV[1]

local exist = redis.call('EXISTS',key)

if exist == 0 then
    return -1 --缓存中目前没有user的zset，应当去数据库中查询。
end

local score = redis.call('ZSCORE',key,unfollowUserId)
if score == false or score == nil then
    return -4; --表示没有关注过这个人
end

redis.call('ZREM',key,unfollowUserId)
return 0;