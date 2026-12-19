local bloomKey = KEYS[1]
local noteId = ARGV[1]


local exist = redis.call('EXISTS',bloomKey)
if exist == 0 then
    return -1
end


return redis.call('BF.EXISTS',bloomKey,noteId);
