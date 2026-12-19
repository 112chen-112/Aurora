local key = KEYS[1]
local exist = redis.call('EXISTS',key)

if exist == 1 then
    return 0
end
local zaddArgs = {}

for i = 1,#ARGV - 1,2 do
    table.insert(zaddArgs,ARGV[i])
    table.insert(zaddArgs,ARGV[i+1])
end
local es = ARGV[#ARGV]

if #zaddArgs > 0 then
    redis.call('ZADD', key, unpack(zaddArgs))
    redis.call('EXPIRE',key,es)
end

return 0