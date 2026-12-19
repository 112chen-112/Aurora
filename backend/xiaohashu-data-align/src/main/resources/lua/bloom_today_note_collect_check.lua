local key = KEYS[1] -- 操作的 Redis Key
local noteIdAndNoteCreatorId = ARGV[1] -- Redis Value

local exist = redis.call('EXISTS',key)
if exist == 0 then
    redis.call('BF.ADD',key,'')
    redis.call('EXPIRES',key,60*60*24)
end

return redis.call('BF.EXISTS', key, noteIdAndNoteCreatorId)