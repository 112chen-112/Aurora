-- 只更新已有缓存。先按笔记更新本批分数，再淘汰热度最低的多余记录。
local key = KEYS[1]
if redis.call('EXISTS', key) == 0 then return -1 end
for i = 1, #ARGV, 2 do
    redis.call('ZADD', key, ARGV[i + 1], ARGV[i])
end
redis.call('ZREMRANGEBYRANK', key, 0, -501)
return 0
